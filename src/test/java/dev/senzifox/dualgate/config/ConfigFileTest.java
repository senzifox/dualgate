package dev.senzifox.dualgate.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigFileTest {
	@TempDir
	Path directory;

	@Test
	void writesDefaultsWhenMissing() throws Exception {
		ConfigFile configFile = new ConfigFile(directory.resolve("dualgate.json"));
		assertEquals(DualgateConfig.DEFAULTS, configFile.load());
		assertTrue(Files.readString(configFile.path()).contains("\"unlicensedRegistration\": \"allowlist\""));
	}

	@Test
	void fillsMissingKeysWithDefaults() throws Exception {
		Path path = directory.resolve("dualgate.json");
		Files.writeString(path, "{\"unlicensedRegistration\": \"open\", \"language\": \"en\"}");
		DualgateConfig config = new ConfigFile(path).load();
		assertEquals(UnlicensedRegistration.OPEN, config.unlicensedRegistration());
		assertEquals(Language.EN, config.language());
		assertEquals(DualgateConfig.DEFAULTS.maxLoginAttempts(), config.maxLoginAttempts());
		assertTrue(Files.readString(path).contains("maxLoginAttempts"));
	}

	@Test
	void dropsUnknownKeys() throws Exception {
		Path path = directory.resolve("dualgate.json");
		Files.writeString(path, "{\"unknownKey\": 1}");
		new ConfigFile(path).load();
		assertFalse(Files.readString(path).contains("unknownKey"));
	}

	@Test
	void rejectsValuesOutOfRange() throws Exception {
		Path path = directory.resolve("dualgate.json");
		Files.writeString(path, "{\"maxLoginAttempts\": 0}");
		InvalidConfigException exception = assertThrows(InvalidConfigException.class, () -> new ConfigFile(path).load());
		assertTrue(exception.getMessage().contains("maxLoginAttempts"));
	}

	@Test
	void rejectsUnknownEnumValues() throws Exception {
		Path path = directory.resolve("dualgate.json");
		Files.writeString(path, "{\"unlicensedRegistration\": \"whitelist\"}");
		InvalidConfigException exception = assertThrows(InvalidConfigException.class, () -> new ConfigFile(path).load());
		assertTrue(exception.getMessage().contains("unlicensedRegistration"));
	}
}
