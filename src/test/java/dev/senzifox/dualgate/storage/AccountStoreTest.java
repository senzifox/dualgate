package dev.senzifox.dualgate.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AccountStoreTest {
	@TempDir
	Path directory;

	@Test
	void keepsDataAcrossReopening() throws Exception {
		Path file = directory.resolve("dualgate").resolve("accounts.json");
		UnlicensedAccount account = new UnlicensedAccount("Steve", UUID.randomUUID(), "hash", Instant.parse("2026-12-13T10:00:00Z"), Instant.parse("2026-12-13T10:00:00Z"), "127.0.0.1");
		UUID licensedId = UUID.randomUUID();

		AccountStore store = AccountStore.open(file);
		store.saveAccount(account);
		store.allow("Alex");
		store.rememberLicensed("Notch", licensedId);
		store.close();

		AccountStore reopened = AccountStore.open(file);
		assertEquals(Optional.of(account), reopened.findAccount("steve"));
		assertEquals(Optional.of("Alex"), reopened.findAllowedName("ALEX"));
		assertTrue(reopened.isKnownLicensed("notch"));
		reopened.close();
	}

	@Test
	void looksUpNamesIgnoringCase() throws Exception {
		AccountStore store = AccountStore.open(directory.resolve("accounts.json"));
		store.saveAccount(new UnlicensedAccount("Steve", UUID.randomUUID(), "hash", Instant.EPOCH, Instant.EPOCH, "127.0.0.1"));
		assertTrue(store.findAccount("STEVE").isPresent());
		assertEquals(Optional.of("Steve"), store.deleteAccount("steve").map(UnlicensedAccount::name));
		assertTrue(store.findAccount("Steve").isEmpty());
		store.close();
	}

	@Test
	void reportsWhetherAllowingChangedAnything() throws Exception {
		AccountStore store = AccountStore.open(directory.resolve("accounts.json"));
		assertTrue(store.allow("Alex"));
		assertFalse(store.allow("Alex"));
		assertEquals(List.of("Alex"), store.allowedNames());
		assertEquals(Optional.of("Alex"), store.disallow("alex"));
		assertEquals(List.of(), store.allowedNames());
		store.close();
	}

	@Test
	void refusesAnEmptyFile() throws Exception {
		Path file = directory.resolve("accounts.json");
		Files.writeString(file, "  \n");
		IOException exception = assertThrows(IOException.class, () -> AccountStore.open(file));
		assertTrue(exception.getMessage().contains(file.toString()));
	}

	@Test
	void refusesADamagedFile() throws Exception {
		Path file = directory.resolve("accounts.json");
		Files.writeString(file, "{\"accounts\": [");
		IOException exception = assertThrows(IOException.class, () -> AccountStore.open(file));
		assertTrue(exception.getMessage().contains(file.toString()));
	}

	@Test
	void keepsThePreviousVersionAsBackup() throws Exception {
		Path file = directory.resolve("accounts.json");
		AccountStore store = AccountStore.open(file);
		store.allow("Alex");
		store.allow("Steve");
		store.close();
		AccountStore backup = AccountStore.open(directory.resolve("accounts.json.bak"));
		assertEquals(List.of("Alex"), backup.allowedNames());
		backup.close();
	}
}
