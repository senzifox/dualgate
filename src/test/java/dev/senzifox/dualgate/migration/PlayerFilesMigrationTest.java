package dev.senzifox.dualgate.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PlayerFilesMigrationTest {
	private static final UUID FROM = UUID.fromString("7ec2b36f-a85a-3c8b-9a21-6d8060bd1deb");
	private static final UUID TO = UUID.fromString("31351c6b-0fa4-46ae-8ae2-912bb3dab8ac");

	@TempDir
	Path directory;

	private Path playerData;
	private Path stats;
	private Path advancements;
	private PlayerFilesMigration migration;

	@BeforeEach
	void createDirectories() throws Exception {
		playerData = Files.createDirectories(directory.resolve("data"));
		stats = Files.createDirectories(directory.resolve("stats"));
		advancements = Files.createDirectories(directory.resolve("advancements"));
		migration = new PlayerFilesMigration(playerData, stats, advancements);
	}

	@Test
	void movesEveryFileOfThePlayer() throws Exception {
		Files.writeString(playerData.resolve(FROM + ".dat"), "data");
		Files.writeString(playerData.resolve(FROM + ".dat_old"), "old");
		Files.writeString(stats.resolve(FROM + ".json"), "stats");
		assertEquals(new PlayerFilesMigration.MovedFiles(3, 0), migration.plan(FROM, TO, Optional.empty()).execute());
		assertEquals("data", Files.readString(playerData.resolve(TO + ".dat")));
		assertEquals("stats", Files.readString(stats.resolve(TO + ".json")));
		assertFalse(Files.exists(playerData.resolve(FROM + ".dat")));
	}

	@Test
	void movesNothingWhenThePlayerNeverJoined() throws Exception {
		assertEquals(new PlayerFilesMigration.MovedFiles(0, 0), migration.plan(FROM, TO, Optional.empty()).execute());
	}

	@Test
	void refusesToOverwriteAndKeepsEverythingInPlace() throws Exception {
		Files.writeString(playerData.resolve(FROM + ".dat"), "data");
		Files.writeString(stats.resolve(FROM + ".json"), "stats");
		Files.writeString(stats.resolve(TO + ".json"), "existing");
		assertThrows(PlayerFilesMigration.TargetFilesExistException.class, () -> migration.plan(FROM, TO, Optional.empty()));
		assertTrue(Files.exists(playerData.resolve(FROM + ".dat")));
		assertEquals("existing", Files.readString(stats.resolve(TO + ".json")));
	}

	@Test
	void backsUpEveryLicensedFileItReplaces() throws Exception {
		Files.writeString(playerData.resolve(FROM + ".dat"), "data");
		Files.writeString(playerData.resolve(TO + ".dat"), "licensed data");
		Files.writeString(playerData.resolve(TO + ".dat_old"), "licensed old data");
		Files.writeString(stats.resolve(TO + ".json"), "licensed stats");
		Path backup = directory.resolve("backup");
		assertEquals(new PlayerFilesMigration.MovedFiles(1, 2), migration.plan(FROM, TO, Optional.of(backup)).execute());
		assertEquals("data", Files.readString(playerData.resolve(TO + ".dat")));
		assertFalse(Files.exists(playerData.resolve(TO + ".dat_old")));
		assertEquals("licensed data", Files.readString(backup.resolve("data").resolve(TO + ".dat")));
		assertEquals("licensed old data", Files.readString(backup.resolve("data").resolve(TO + ".dat_old")));
		assertEquals("licensed stats", Files.readString(stats.resolve(TO + ".json")));
	}

	@Test
	void leavesEveryFileInPlaceUntilThePlanIsExecuted() throws Exception {
		Files.writeString(playerData.resolve(FROM + ".dat"), "data");
		Files.writeString(playerData.resolve(TO + ".dat"), "licensed data");
		Path backup = directory.resolve("backup");
		migration.plan(FROM, TO, Optional.of(backup));
		assertEquals("data", Files.readString(playerData.resolve(FROM + ".dat")));
		assertEquals("licensed data", Files.readString(playerData.resolve(TO + ".dat")));
		assertFalse(Files.exists(backup));
	}

	@Test
	void keepsMigratedFilesWhenRepeatedWithABackup() throws Exception {
		Files.writeString(playerData.resolve(FROM + ".dat"), "data");
		Optional<Path> backup = Optional.of(directory.resolve("backup"));
		migration.plan(FROM, TO, backup).execute();
		assertEquals(new PlayerFilesMigration.MovedFiles(0, 0), migration.plan(FROM, TO, backup).execute());
		assertEquals("data", Files.readString(playerData.resolve(TO + ".dat")));
	}

	@Test
	void restoresTheBackupWhenOneMoveFails() throws Exception {
		assumeTrue(directory.getFileSystem().supportedFileAttributeViews().contains("posix"));
		assumeTrue(!"root".equals(System.getProperty("user.name")));
		Files.writeString(playerData.resolve(FROM + ".dat"), "data");
		Files.writeString(playerData.resolve(TO + ".dat"), "licensed data");
		Files.writeString(advancements.resolve(FROM + ".json"), "advancements");
		Files.setPosixFilePermissions(advancements, PosixFilePermissions.fromString("r-xr-xr-x"));
		try {
			assertThrows(IOException.class, () -> migration.plan(FROM, TO, Optional.of(directory.resolve("backup"))).execute());
		} finally {
			Files.setPosixFilePermissions(advancements, PosixFilePermissions.fromString("rwxr-xr-x"));
		}
		assertEquals("data", Files.readString(playerData.resolve(FROM + ".dat")));
		assertEquals("licensed data", Files.readString(playerData.resolve(TO + ".dat")));
	}

	@Test
	void movesFilesBackWhenOneMoveFails() throws Exception {
		assumeTrue(directory.getFileSystem().supportedFileAttributeViews().contains("posix"));
		assumeTrue(!"root".equals(System.getProperty("user.name")));
		Files.writeString(playerData.resolve(FROM + ".dat"), "data");
		Files.writeString(advancements.resolve(FROM + ".json"), "advancements");
		Files.setPosixFilePermissions(advancements, PosixFilePermissions.fromString("r-xr-xr-x"));
		try {
			assertThrows(IOException.class, () -> migration.plan(FROM, TO, Optional.empty()).execute());
		} finally {
			Files.setPosixFilePermissions(advancements, PosixFilePermissions.fromString("rwxr-xr-x"));
		}
		assertTrue(Files.exists(playerData.resolve(FROM + ".dat")));
		assertFalse(Files.exists(playerData.resolve(TO + ".dat")));
		assertTrue(Files.exists(advancements.resolve(FROM + ".json")));
	}
}
