package dev.senzifox.dualgate;

import dev.senzifox.dualgate.config.ConfigFile;
import dev.senzifox.dualgate.config.DualgateConfig;
import dev.senzifox.dualgate.config.InvalidConfigException;
import dev.senzifox.dualgate.text.Language;
import dev.senzifox.dualgate.credential.LoginLockouts;
import dev.senzifox.dualgate.credential.PasswordHasher;
import dev.senzifox.dualgate.login.LoginGate;
import dev.senzifox.dualgate.login.PendingLogins;
import dev.senzifox.dualgate.session.IpSessions;
import dev.senzifox.dualgate.storage.AccountStore;
import dev.senzifox.dualgate.text.Languages;
import java.io.IOException;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public final class DualgateRuntime implements AutoCloseable {
	private static final int HASHING_THREADS = 2;
	private static final int HASHING_QUEUE_CAPACITY = 16;

	private final MinecraftServer server;
	private final ConfigFile configFile;
	private final AccountStore store;
	private final LoginLockouts lockouts = new LoginLockouts();
	private final PendingLogins pendingLogins = new PendingLogins();
	private final IpSessions ipSessions = new IpSessions();
	private final LoginGate loginGate = new LoginGate(this);
	private final ExecutorService hashingExecutor;
	private final Set<UUID> playersChangingPassword = ConcurrentHashMap.newKeySet();
	private volatile DualgateConfig config;
	private volatile Languages languages;

	private DualgateRuntime(MinecraftServer server, ConfigFile configFile, DualgateConfig config, Languages languages, AccountStore store) {
		this.server = server;
		this.configFile = configFile;
		this.config = config;
		this.languages = languages;
		this.store = store;
		AtomicInteger threadNumber = new AtomicInteger();
		this.hashingExecutor = new ThreadPoolExecutor(
			HASHING_THREADS,
			HASHING_THREADS,
			0,
			TimeUnit.MILLISECONDS,
			new ArrayBlockingQueue<>(HASHING_QUEUE_CAPACITY),
			runnable -> {
				Thread thread = new Thread(runnable, "DualGate hashing #" + threadNumber.incrementAndGet());
				thread.setDaemon(true);
				return thread;
			}
		);
	}

	public static DualgateRuntime start(MinecraftServer server, ConfigFile configFile) throws InvalidConfigException, IOException {
		DualgateConfig config = configFile.load();
		Languages languages = loadLanguages(config, configFile);
		AccountStore store = AccountStore.open(server.getServerDirectory().resolve("dualgate").resolve("accounts.json"));
		return new DualgateRuntime(server, configFile, config, languages, store);
	}

	public MinecraftServer server() {
		return server;
	}

	public DualgateConfig config() {
		return config;
	}

	public Language language() {
		return languages.defaultLanguage();
	}

	public Language languageOf(ServerPlayer player) {
		return languages.forClient(player.clientInformation().language());
	}

	public Language languageOf(CommandSourceStack source) {
		ServerPlayer player = source.getPlayer();
		return player == null ? language() : languageOf(player);
	}

	public Languages languages() {
		return languages;
	}

	public void reloadConfig() throws InvalidConfigException {
		DualgateConfig reloaded = configFile.load();
		languages = loadLanguages(reloaded, configFile);
		config = reloaded;
	}

	private static Languages loadLanguages(DualgateConfig config, ConfigFile configFile) throws InvalidConfigException {
		try {
			return Languages.load(configFile.path().resolveSibling("dualgate").resolve("lang"), config.language());
		} catch (IOException exception) {
			throw new InvalidConfigException(configFile.path() + ": " + exception.getMessage(), exception);
		}
	}

	public AccountStore store() {
		return store;
	}

	public LoginLockouts lockouts() {
		return lockouts;
	}

	public PendingLogins pendingLogins() {
		return pendingLogins;
	}

	public IpSessions ipSessions() {
		return ipSessions;
	}

	public LoginGate loginGate() {
		return loginGate;
	}

	public PasswordHasher passwordHasher() {
		return new PasswordHasher(config.hashIterations());
	}

	public <T> CompletableFuture<T> hashAsync(Supplier<T> hashing) {
		try {
			return CompletableFuture.supplyAsync(hashing, hashingExecutor);
		} catch (RejectedExecutionException exception) {
			return CompletableFuture.failedFuture(exception);
		}
	}

	public static boolean isHashingBusy(Throwable error) {
		Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
		return cause instanceof RejectedExecutionException;
	}

	public Set<UUID> playersChangingPassword() {
		return playersChangingPassword;
	}

	@Override
	public void close() throws InterruptedException {
		hashingExecutor.shutdown();
		store.close();
	}
}
