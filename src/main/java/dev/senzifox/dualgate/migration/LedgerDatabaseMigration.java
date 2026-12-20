package dev.senzifox.dualgate.migration;

import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;

public final class LedgerDatabaseMigration {
	private static final String DRIVER_CLASS = "org.sqlite.JDBC";
	private static final int BUSY_TIMEOUT_MILLISECONDS = 5_000;

	private final Path databaseFile;

	public LedgerDatabaseMigration(Path databaseFile) {
		this.databaseFile = databaseFile;
	}

	public int migrate(UUID from, UUID to, String toName) throws LedgerMigrationException {
		if (Files.notExists(databaseFile)) {
			throw new LedgerMigrationException("database not found: " + databaseFile);
		}
		try {
			Class.forName(DRIVER_CLASS);
		} catch (ClassNotFoundException exception) {
			throw new LedgerMigrationException("sqlite driver is not loaded, is Ledger installed?", exception);
		}
		try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + databaseFile.toAbsolutePath())) {
			connection.setAutoCommit(false);
			try (PreparedStatement timeout = connection.prepareStatement("PRAGMA busy_timeout = " + BUSY_TIMEOUT_MILLISECONDS)) {
				timeout.execute();
			}
			try {
				int movedActions = migrate(connection, from, to, toName);
				connection.commit();
				return movedActions;
			} catch (SQLException | RuntimeException exception) {
				connection.rollback();
				throw exception;
			}
		} catch (SQLException exception) {
			throw new LedgerMigrationException(exception.getMessage(), exception);
		}
	}

	private static int migrate(Connection connection, UUID from, UUID to, String toName) throws SQLException {
		Optional<Boolean> isBinary = detectBinaryIds(connection);
		if (isBinary.isEmpty()) {
			return 0;
		}
		Optional<Integer> fromRow = findRow(connection, encode(from, isBinary.get()));
		if (fromRow.isEmpty()) {
			return 0;
		}
		Optional<Integer> toRow = findRow(connection, encode(to, isBinary.get()));
		if (toRow.isEmpty()) {
			try (PreparedStatement rekey = connection.prepareStatement("UPDATE players SET player_id = ?, player_name = ? WHERE id = ?")) {
				rekey.setObject(1, encode(to, isBinary.get()));
				rekey.setString(2, toName);
				rekey.setInt(3, fromRow.get());
				rekey.executeUpdate();
			}
			return countActions(connection, fromRow.get());
		}
		int movedActions;
		try (PreparedStatement move = connection.prepareStatement("UPDATE actions SET player_id = ? WHERE player_id = ?")) {
			move.setInt(1, toRow.get());
			move.setInt(2, fromRow.get());
			movedActions = move.executeUpdate();
		}
		try (PreparedStatement remove = connection.prepareStatement("DELETE FROM players WHERE id = ?")) {
			remove.setInt(1, fromRow.get());
			remove.executeUpdate();
		}
		return movedActions;
	}

	private static Optional<Boolean> detectBinaryIds(Connection connection) throws SQLException {
		try (PreparedStatement statement = connection.prepareStatement("SELECT typeof(player_id) FROM players LIMIT 1");
			ResultSet result = statement.executeQuery()) {
			if (!result.next()) {
				return Optional.empty();
			}
			return Optional.of("blob".equals(result.getString(1)));
		}
	}

	private static Optional<Integer> findRow(Connection connection, Object encodedId) throws SQLException {
		try (PreparedStatement statement = connection.prepareStatement("SELECT id FROM players WHERE player_id = ?")) {
			statement.setObject(1, encodedId);
			try (ResultSet result = statement.executeQuery()) {
				return result.next() ? Optional.of(result.getInt(1)) : Optional.empty();
			}
		}
	}

	private static int countActions(Connection connection, int row) throws SQLException {
		try (PreparedStatement statement = connection.prepareStatement("SELECT COUNT(*) FROM actions WHERE player_id = ?")) {
			statement.setInt(1, row);
			try (ResultSet result = statement.executeQuery()) {
				return result.next() ? result.getInt(1) : 0;
			}
		}
	}

	private static Object encode(UUID id, boolean isBinary) {
		if (!isBinary) {
			return id.toString();
		}
		return ByteBuffer.allocate(16).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).array();
	}

	public static final class LedgerMigrationException extends Exception {
		public LedgerMigrationException(String message) {
			super(message);
		}

		public LedgerMigrationException(String message, Throwable cause) {
			super(message, cause);
		}
	}
}
