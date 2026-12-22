package dev.senzifox.dualgate.migration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class PlayerFilesMigration {
	private static final List<String> SUFFIXES = List.of(".dat", ".dat_old", ".json");

	private final List<Path> directories;

	private record Move(Path source, Path target) {
	}

	public record MovedFiles(int migrated, int backedUp) {
	}

	public static final class Plan {
		private final List<Move> backups;
		private final List<Move> migrations;

		private Plan(List<Move> backups, List<Move> migrations) {
			this.backups = backups;
			this.migrations = migrations;
		}

		public MovedFiles execute() throws IOException {
			List<Move> moves = new ArrayList<>(backups);
			moves.addAll(migrations);
			moveAll(moves);
			return new MovedFiles(migrations.size(), backups.size());
		}
	}

	public PlayerFilesMigration(Path playerDataDirectory, Path statsDirectory, Path advancementsDirectory) {
		this.directories = List.of(playerDataDirectory, statsDirectory, advancementsDirectory);
	}

	public Plan plan(UUID from, UUID to, Optional<Path> backupDirectory) throws TargetFilesExistException {
		List<Move> backups = new ArrayList<>();
		List<Move> migrations = new ArrayList<>();
		for (Path directory : directories) {
			List<String> sourceSuffixes = existingSuffixes(directory, from);
			if (sourceSuffixes.isEmpty()) {
				continue;
			}
			for (String suffix : existingSuffixes(directory, to)) {
				Path existing = directory.resolve(to + suffix);
				Path backup = backupDirectory.orElseThrow(() -> new TargetFilesExistException(existing));
				backups.add(new Move(existing, backup.resolve(directory.getFileName()).resolve(existing.getFileName())));
			}
			for (String suffix : sourceSuffixes) {
				migrations.add(new Move(directory.resolve(from + suffix), directory.resolve(to + suffix)));
			}
		}
		return new Plan(backups, migrations);
	}

	private static List<String> existingSuffixes(Path directory, UUID id) {
		return SUFFIXES.stream().filter(suffix -> Files.exists(directory.resolve(id + suffix))).toList();
	}

	private static void moveAll(List<Move> moves) throws IOException {
		List<Move> done = new ArrayList<>();
		try {
			for (Move move : moves) {
				Files.createDirectories(move.target().getParent());
				Files.move(move.source(), move.target());
				done.add(move);
			}
		} catch (IOException exception) {
			for (Move move : done.reversed()) {
				try {
					Files.move(move.target(), move.source());
				} catch (IOException rollbackException) {
					exception.addSuppressed(rollbackException);
				}
			}
			throw exception;
		}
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
