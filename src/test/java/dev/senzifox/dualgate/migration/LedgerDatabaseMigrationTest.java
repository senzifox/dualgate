package dev.senzifox.dualgate.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LedgerDatabaseMigrationTest {
	private static final UUID UNLICENSED = UUID.fromString("7ec2b36f-a85a-3c8b-9a21-6d8060bd1deb");
	private static final UUID LICENSED = UUID.fromString("31351c6b-0fa4-46ae-8ae2-912bb3dab8ac");
	private static final UUID OTHER = UUID.fromString("0d0c4bb7-cc14-4b14-bd17-4d2b8e0e7f55");

	@TempDir
	Path directory;

	@Test
	void rekeysTheRowWhenIdsAreBinary() throws Exception {
		Path file = createDatabase("BLOB");
		insertPlayer(file, 1, binary(UNLICENSED), "Steve", true);
		insertPlayer(file, 2, binary(OTHER), "Alex", true);
		insertActions(file, 1, 3);
		assertEquals(3, new LedgerDatabaseMigration(file).migrate(UNLICENSED, LICENSED, "Steve"));
		assertEquals(1, rowOf(file, binary(LICENSED)));
		assertEquals(0, rowOf(file, binary(UNLICENSED)));
		assertEquals(2, rowOf(file, binary(OTHER)));
	}

	@Test
	void rekeysTheRowWhenIdsAreText() throws Exception {
		Path file = createDatabase("VARCHAR(36)");
		insertPlayer(file, 1, UNLICENSED.toString(), "Steve", false);
		insertActions(file, 1, 2);
		assertEquals(2, new LedgerDatabaseMigration(file).migrate(UNLICENSED, LICENSED, "Steve"));
		assertEquals(1, rowOf(file, LICENSED.toString()));
	}

	@Test
	void movesActionsToTheExistingRowOfTheLicensedPlayer() throws Exception {
		Path file = createDatabase("BLOB");
		insertPlayer(file, 1, binary(UNLICENSED), "Steve", true);
		insertPlayer(file, 2, binary(LICENSED), "Steve", true);
		insertActions(file, 1, 4);
		insertActions(file, 2, 1);
		assertEquals(4, new LedgerDatabaseMigration(file).migrate(UNLICENSED, LICENSED, "Steve"));
		assertEquals(0, rowOf(file, binary(UNLICENSED)));
		assertEquals(5, countActions(file, 2));
		assertEquals(0, countActions(file, 1));
	}

	@Test
	void changesNothingWhenTheUnlicensedPlayerHasNoRow() throws Exception {
		Path file = createDatabase("BLOB");
		insertPlayer(file, 1, binary(OTHER), "Alex", true);
		assertEquals(0, new LedgerDatabaseMigration(file).migrate(UNLICENSED, LICENSED, "Steve"));
		assertEquals(1, rowOf(file, binary(OTHER)));
	}

	@Test
	void changesNothingWhenThereAreNoPlayers() throws Exception {
		Path file = createDatabase("BLOB");
		assertEquals(0, new LedgerDatabaseMigration(file).migrate(UNLICENSED, LICENSED, "Steve"));
	}

	@Test
	void rejectsAMissingDatabase() {
		LedgerDatabaseMigration migration = new LedgerDatabaseMigration(directory.resolve("missing.sqlite"));
		assertThrows(LedgerDatabaseMigration.LedgerMigrationException.class, () -> migration.migrate(UNLICENSED, LICENSED, "Steve"));
	}

	@Test
	void rejectsADatabaseWithoutLedgerTables() throws Exception {
		Path file = directory.resolve("other.sqlite");
		try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file)) {
			connection.createStatement().execute("CREATE TABLE unrelated (id INTEGER)");
		}
		LedgerDatabaseMigration migration = new LedgerDatabaseMigration(file);
		assertThrows(LedgerDatabaseMigration.LedgerMigrationException.class, () -> migration.migrate(UNLICENSED, LICENSED, "Steve"));
	}

	private Path createDatabase(String idType) throws Exception {
		Path file = directory.resolve("ledger.sqlite");
		try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file); Statement statement = connection.createStatement()) {
			statement.execute("CREATE TABLE players (id INTEGER PRIMARY KEY, player_id " + idType + " NOT NULL UNIQUE, player_name VARCHAR(16) NOT NULL)");
			statement.execute("CREATE TABLE actions (id INTEGER PRIMARY KEY AUTOINCREMENT, player_id INTEGER NOT NULL REFERENCES players(id))");
		}
		return file;
	}

	private static void insertPlayer(Path file, int row, Object playerId, String name, boolean isBinary) throws Exception {
		try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file);
			PreparedStatement statement = connection.prepareStatement("INSERT INTO players (id, player_id, player_name) VALUES (?, ?, ?)")) {
			statement.setInt(1, row);
			statement.setObject(2, playerId);
			statement.setString(3, name);
			statement.executeUpdate();
		}
	}

	private static void insertActions(Path file, int row, int count) throws Exception {
		try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file);
			PreparedStatement statement = connection.prepareStatement("INSERT INTO actions (player_id) VALUES (?)")) {
			for (int index = 0; index < count; index++) {
				statement.setInt(1, row);
				statement.executeUpdate();
			}
		}
	}

	private static int rowOf(Path file, Object playerId) throws Exception {
		try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file);
			PreparedStatement statement = connection.prepareStatement("SELECT id FROM players WHERE player_id = ?")) {
			statement.setObject(1, playerId);
			try (ResultSet result = statement.executeQuery()) {
				return result.next() ? result.getInt(1) : 0;
			}
		}
	}

	private static int countActions(Path file, int row) throws Exception {
		try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file);
			PreparedStatement statement = connection.prepareStatement("SELECT COUNT(*) FROM actions WHERE player_id = ?")) {
			statement.setInt(1, row);
			try (ResultSet result = statement.executeQuery()) {
				result.next();
				return result.getInt(1);
			}
		}
	}

	private static byte[] binary(UUID id) {
		return ByteBuffer.allocate(16).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).array();
	}
}
