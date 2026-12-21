package dev.senzifox.dualgate.migration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class PlayerFilesMigration {
	private static final List<String> SUFFIXES = List.of(".dat", ".dat_old", ".json");

	private final List<Path> directories;

	public PlayerFilesMigration(Path playerDataDirectory, Path statsDirectory, Path advancementsDirectory) {
		this.directories = List.of(playerDataDirectory, statsDirectory, advancementsDirectory);
	}

	public int migrate(UUID from, UUID to) throws IOException, TargetFilesExistException {
		List<Path[]> moves = new ArrayList<>();
		for (Path directory : directories) {
			for (String suffix : SUFFIXES) {
				Path source = directory.resolve(from + suffix);
				if (Files.notExists(source)) {
					continue;
				}
				Path target = directory.resolve(to + suffix);
				if (Files.exists(target)) {
					throw new TargetFilesExistException(target);
				}
				moves.add(new Path[] {source, target});
			}
		}
		List<Path[]> done = new ArrayList<>();
		try {
			for (Path[] move : moves) {
				Files.move(move[0], move[1]);
				done.add(move);
			}
		} catch (IOException exception) {
			for (Path[] move : done.reversed()) {
				try {
					Files.move(move[1], move[0]);
				} catch (IOException rollbackException) {
					exception.addSuppressed(rollbackException);
				}
			}
			throw exception;
		}
		return moves.size();
	}

	public static final class TargetFilesExistException extends Exception {
		private final Path target;

		public TargetFilesExistException(Path target) {
			super("already exists: " + target);
			this.target = target;
		}

		public Path target() {
			return target;
		}
	}
}
