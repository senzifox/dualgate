package dev.senzifox.dualgate.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

public final class ConfigFile {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private final Path path;

	public ConfigFile(Path path) {
		this.path = path;
	}

	public Path path() {
		return path;
	}

	public DualgateConfig load() throws InvalidConfigException {
		try {
			if (Files.notExists(path)) {
				write(GSON.toJsonTree(DualgateConfig.DEFAULTS).getAsJsonObject());
				return DualgateConfig.DEFAULTS;
			}
			JsonObject stored = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
			JsonObject merged = GSON.toJsonTree(DualgateConfig.DEFAULTS).getAsJsonObject();
			for (Map.Entry<String, JsonElement> entry : stored.entrySet()) {
				if (merged.has(entry.getKey())) {
					merged.add(entry.getKey(), entry.getValue());
				}
			}
			DualgateConfig config = GSON.fromJson(merged, DualgateConfig.class);
			if (!merged.equals(stored)) {
				write(merged);
			}
			return config;
		} catch (IOException | RuntimeException exception) {
			throw new InvalidConfigException(path + ": " + rootMessage(exception), exception);
		}
	}

	private static String rootMessage(Throwable throwable) {
		Throwable root = throwable;
		while (root.getCause() != null && root.getCause() != root) {
			root = root.getCause();
		}
		return root.getMessage();
	}

	private void write(JsonObject json) throws IOException {
		Files.createDirectories(path.getParent());
		Files.writeString(path, GSON.toJson(json) + System.lineSeparator());
	}
}
