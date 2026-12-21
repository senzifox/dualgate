package dev.senzifox.dualgate.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;
import dev.senzifox.dualgate.PlayerNames;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AccountStore implements AutoCloseable {
	private static final Logger LOGGER = LoggerFactory.getLogger("dualgate");
	private static final Gson GSON = new GsonBuilder()
		.setPrettyPrinting()
		.registerTypeAdapter(Instant.class, new InstantAdapter())
		.create();

	private final Path file;
	private final Map<String, UnlicensedAccount> accountsByKey = new HashMap<>();
	private final Map<String, String> allowedNamesByKey = new HashMap<>();
	private final Map<String, UUID> licensedIdsByKey = new HashMap<>();
	private final ExecutorService writer = Executors.newSingleThreadExecutor(runnable -> {
		Thread thread = new Thread(runnable, "Dualgate store writer");
		thread.setDaemon(true);
		return thread;
	});

	private AccountStore(Path file) {
		this.file = file;
	}

	public static AccountStore open(Path file) throws IOException {
		AccountStore store = new AccountStore(file);
		if (Files.notExists(file)) {
			return store;
		}
		String json = Files.readString(file);
		if (json.isBlank()) {
			throw new IOException(file + " is empty, restore it from " + backupOf(file).getFileName() + " or delete it to start without accounts");
		}
		try {
			store.restore(GSON.fromJson(json, StoreSnapshot.class));
		} catch (RuntimeException exception) {
			throw new IOException(file + " is damaged (" + exception.getMessage() + "), fix it or restore it from " + backupOf(file).getFileName(), exception);
		}
		return store;
	}

	public synchronized Optional<UnlicensedAccount> findAccount(String name) {
		return Optional.ofNullable(accountsByKey.get(PlayerNames.key(name)));
	}

	public synchronized void saveAccount(UnlicensedAccount account) {
		accountsByKey.put(PlayerNames.key(account.name()), account);
		scheduleWrite();
	}

	public synchronized Optional<UnlicensedAccount> deleteAccount(String name) {
		UnlicensedAccount removed = accountsByKey.remove(PlayerNames.key(name));
		if (removed != null) {
			scheduleWrite();
		}
		return Optional.ofNullable(removed);
	}

	public synchronized List<UnlicensedAccount> accounts() {
		return accountsByKey.values().stream().sorted(Comparator.comparing(account -> PlayerNames.key(account.name()))).toList();
	}

	public synchronized Optional<String> findAllowedName(String name) {
		return Optional.ofNullable(allowedNamesByKey.get(PlayerNames.key(name)));
	}

	public synchronized boolean allow(String name) {
		String previous = allowedNamesByKey.put(PlayerNames.key(name), name);
		if (name.equals(previous)) {
			return false;
		}
		scheduleWrite();
		return true;
	}

	public synchronized Optional<String> disallow(String name) {
		String removed = allowedNamesByKey.remove(PlayerNames.key(name));
		if (removed != null) {
			scheduleWrite();
		}
		return Optional.ofNullable(removed);
	}

	public synchronized List<String> allowedNames() {
		return allowedNamesByKey.values().stream().sorted(Comparator.comparing(PlayerNames::key)).toList();
	}

	public synchronized boolean isKnownLicensed(String name) {
		return licensedIdsByKey.containsKey(PlayerNames.key(name));
	}

	public synchronized Optional<UUID> findLicensedId(String name) {
		return Optional.ofNullable(licensedIdsByKey.get(PlayerNames.key(name)));
	}

	public synchronized void rememberLicensed(String name, UUID id) {
		if (!id.equals(licensedIdsByKey.put(PlayerNames.key(name), id))) {
			scheduleWrite();
		}
	}

	@Override
	public void close() throws InterruptedException {
		writer.shutdown();
		if (!writer.awaitTermination(10, TimeUnit.SECONDS)) {
			LOGGER.error("Timed out writing {}", file);
		}
	}

	private void restore(StoreSnapshot snapshot) {
		for (UnlicensedAccount account : snapshot.accounts()) {
			accountsByKey.put(PlayerNames.key(account.name()), account);
		}
		for (String name : snapshot.allowedNames()) {
			allowedNamesByKey.put(PlayerNames.key(name), name);
		}
		snapshot.licensedNames().forEach((name, id) -> licensedIdsByKey.put(PlayerNames.key(name), id));
	}

	private void scheduleWrite() {
		String json = GSON.toJson(new StoreSnapshot(accounts(), allowedNames(), licensedIdsByKey));
		writer.execute(() -> {
			try {
				writeAtomically(json);
			} catch (IOException exception) {
				LOGGER.error("Failed to write {}", file, exception);
			}
		});
	}

	private void writeAtomically(String json) throws IOException {
		Files.createDirectories(file.getParent());
		Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
		ByteBuffer bytes = ByteBuffer.wrap((json + System.lineSeparator()).getBytes(StandardCharsets.UTF_8));
		try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
			while (bytes.hasRemaining()) {
				channel.write(bytes);
			}
			channel.force(true);
		}
		if (Files.exists(file)) {
			Files.copy(file, backupOf(file), StandardCopyOption.REPLACE_EXISTING);
		}
		Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
	}

	private static Path backupOf(Path file) {
		return file.resolveSibling(file.getFileName() + ".bak");
	}

	private record StoreSnapshot(List<UnlicensedAccount> accounts, List<String> allowedNames, Map<String, UUID> licensedNames) {
		private StoreSnapshot {
			accounts = accounts == null ? List.of() : List.copyOf(accounts);
			allowedNames = allowedNames == null ? List.of() : List.copyOf(allowedNames);
			licensedNames = licensedNames == null ? Map.of() : Map.copyOf(licensedNames);
		}
	}

	private static final class InstantAdapter extends TypeAdapter<Instant> {
		@Override
		public void write(JsonWriter out, Instant value) throws IOException {
			if (value == null) {
				out.nullValue();
			} else {
				out.value(value.toString());
			}
		}

		@Override
		public Instant read(JsonReader in) throws IOException {
			if (in.peek() == JsonToken.NULL) {
				in.nextNull();
				return null;
			}
			try {
				return Instant.parse(in.nextString());
			} catch (RuntimeException exception) {
				throw new UncheckedIOException(new IOException("Invalid timestamp", exception));
			}
		}
	}
}
