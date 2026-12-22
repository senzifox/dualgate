package dev.senzifox.dualgate.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import dev.senzifox.dualgate.Dualgate;
import dev.senzifox.dualgate.DualgateRuntime;
import dev.senzifox.dualgate.PlayerNames;
import dev.senzifox.dualgate.config.InvalidConfigException;
import dev.senzifox.dualgate.text.Language;
import dev.senzifox.dualgate.login.UnlicensedLogin;
import dev.senzifox.dualgate.login.UnlicensedProfiles;
import dev.senzifox.dualgate.migration.LedgerDatabaseMigration;
import dev.senzifox.dualgate.migration.PlayerFilesMigration;
import dev.senzifox.dualgate.storage.AccountStore;
import dev.senzifox.dualgate.storage.UnlicensedAccount;
import dev.senzifox.dualgate.text.Message;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Function;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.PlayerList;
import net.minecraft.server.players.UserWhiteListEntry;
import net.minecraft.world.level.storage.LevelResource;

public final class DualgateCommand {
	private static final String NAME_ARGUMENT = "name";
	private static final String LICENSED_ID_ARGUMENT = "licensedId";
	private static final String FORCE_LITERAL = "force";
	private static final DateTimeFormatter BACKUP_TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

	private DualgateCommand() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("dualgate")
			.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_ADMINS))
			.then(nameCommand("allow", DualgateCommand::allow))
			.then(nameCommand("disallow", DualgateCommand::disallow))
			.then(nameCommand("reset", DualgateCommand::reset))
			.then(Commands.literal("migrate").then(withForce(
				Commands.argument(NAME_ARGUMENT, StringArgument.word()).then(withForce(
					Commands.argument(LICENSED_ID_ARGUMENT, UuidArgument.uuid()),
					context -> Optional.of(UuidArgument.getUuid(context, LICENSED_ID_ARGUMENT))
				)),
				context -> Optional.empty()
			)))
			.then(Commands.literal("session").then(Commands.literal("revoke").then(Commands.argument(NAME_ARGUMENT, StringArgument.word())
				.executes(context -> withRuntime(context, (source, runtime) -> revokeSession(source, runtime, StringArgument.getString(context, NAME_ARGUMENT)))))))
			.then(Commands.literal("list").executes(context -> withRuntime(context, DualgateCommand::list)))
			.then(Commands.literal("reload").executes(context -> withRuntime(context, DualgateCommand::reload))));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> nameCommand(String literal, NameAction action) {
		return Commands.literal(literal).then(Commands.argument(NAME_ARGUMENT, StringArgument.word())
			.executes(context -> withRuntime(context, (source, runtime) -> {
				String name = StringArgument.getString(context, NAME_ARGUMENT);
				if (!PlayerNames.isAccountName(name)) {
					source.sendFailure(Message.INVALID_NAME.text(runtime.languageOf(source)));
					return 0;
				}
				return action.run(source, runtime, name);
			})));
	}

	private static <T> RequiredArgumentBuilder<CommandSourceStack, T> withForce(
		RequiredArgumentBuilder<CommandSourceStack, T> argument,
		Function<CommandContext<CommandSourceStack>, Optional<UUID>> licensedId
	) {
		return argument
			.executes(context -> migrate(context, licensedId.apply(context), false))
			.then(Commands.literal(FORCE_LITERAL).executes(context -> migrate(context, licensedId.apply(context), true)));
	}

	private static int migrate(CommandContext<CommandSourceStack> context, Optional<UUID> licensedId, boolean isForced) {
		return withRuntime(context, (source, runtime) -> migrate(source, runtime, StringArgument.getString(context, NAME_ARGUMENT), licensedId, isForced));
	}

	private static int withRuntime(CommandContext<CommandSourceStack> context, BiFunction<CommandSourceStack, DualgateRuntime, Integer> command) {
		return Dualgate.runtime().map(runtime -> command.apply(context.getSource(), runtime)).orElse(0);
	}

	private static int allow(CommandSourceStack source, DualgateRuntime runtime, String name) {
		Language language = runtime.languageOf(source);
		AccountStore store = runtime.store();
		if (store.isKnownLicensed(name)) {
			source.sendFailure(Message.LICENSED_NAME.text(language, name));
			return 0;
		}
		if (store.findAccount(name).isPresent()) {
			source.sendFailure(Message.ALREADY_REGISTERED.text(language, name));
			return 0;
		}
		Optional<String> previouslyAllowed = store.findAllowedName(name).filter(previous -> !previous.equals(name));
		boolean isNewlyAllowed = store.allow(name);
		PlayerList playerList = runtime.server().getPlayerList();
		previouslyAllowed.ifPresent(previous -> playerList.getWhiteList().remove(NameAndId.createOffline(previous)));
		if (playerList.isUsingWhitelist()) {
			playerList.getWhiteList().add(new UserWhiteListEntry(NameAndId.createOffline(name)));
		}
		Message message = isNewlyAllowed ? Message.ALLOWED : Message.ALREADY_ALLOWED;
		source.sendSuccess(() -> message.text(language, name), isNewlyAllowed);
		return 1;
	}

	private static int disallow(CommandSourceStack source, DualgateRuntime runtime, String name) {
		Language language = runtime.languageOf(source);
		Optional<String> removed = runtime.store().disallow(name);
		if (removed.isEmpty()) {
			source.sendFailure(Message.NOT_ALLOWED_YET.text(language, name));
			return 0;
		}
		if (runtime.store().findAccount(name).isEmpty()) {
			runtime.server().getPlayerList().getWhiteList().remove(NameAndId.createOffline(removed.get()));
		}
		source.sendSuccess(() -> Message.DISALLOWED.text(language, removed.get()), true);
		return 1;
	}

	private static int reset(CommandSourceStack source, DualgateRuntime runtime, String name) {
		Language language = runtime.languageOf(source);
		Optional<UnlicensedAccount> deleted = runtime.store().deleteAccount(name);
		if (deleted.isEmpty()) {
			source.sendFailure(Message.NO_ACCOUNT.text(language, name));
			return 0;
		}
		runtime.ipSessions().revoke(PlayerNames.key(name));
		runtime.store().allow(deleted.get().name());
		source.sendSuccess(() -> Message.PASSWORD_RESET.text(language, deleted.get().name()), true);
		return 1;
	}

	private static int migrate(CommandSourceStack source, DualgateRuntime runtime, String name, Optional<UUID> explicitLicensedId, boolean isForced) {
		Language language = runtime.languageOf(source);
		Optional<UnlicensedAccount> account = runtime.store().findAccount(name);
		if (account.isEmpty()) {
			source.sendFailure(Message.NO_ACCOUNT.text(language, name));
			return 0;
		}
		Optional<UUID> licensedId = explicitLicensedId.or(() -> runtime.store().findLicensedId(name));
		if (licensedId.isEmpty()) {
			source.sendFailure(Message.LICENSED_ID_UNKNOWN.text(language, name));
			return 0;
		}
		if (UnlicensedProfiles.isUnlicensed(licensedId.get())) {
			source.sendFailure(Message.MIGRATION_TARGET_UNLICENSED.text(language, licensedId.get()));
			return 0;
		}
		PlayerList playerList = runtime.server().getPlayerList();
		boolean isUnlicensedLoggingIn = runtime.pendingLogins().find(name).filter(UnlicensedLogin::isConnected).isPresent();
		if (isUnlicensedLoggingIn || playerList.getPlayer(account.get().id()) != null || playerList.getPlayer(licensedId.get()) != null) {
			source.sendFailure(Message.MIGRATION_PLAYER_ONLINE.text(language));
			return 0;
		}
		MinecraftServer server = runtime.server();
		PlayerFilesMigration migration = new PlayerFilesMigration(
			server.getWorldPath(LevelResource.PLAYER_DATA_DIR),
			server.getWorldPath(LevelResource.PLAYER_STATS_DIR),
			server.getWorldPath(LevelResource.PLAYER_ADVANCEMENTS_DIR)
		);
		try {
			Path backupDirectory = Path.of("dualgate", "backups", licensedId.get() + "-" + LocalDateTime.now().format(BACKUP_TIMESTAMP));
			PlayerFilesMigration.Plan plan = migration.plan(
				account.get().id(),
				licensedId.get(),
				isForced ? Optional.of(server.getServerDirectory().resolve(backupDirectory)) : Optional.empty()
			);
			NameAndId unlicensed = NameAndId.createOffline(account.get().name());
			NameAndId licensed = server.services().nameToIdCache().get(licensedId.get())
				.orElseGet(() -> new NameAndId(licensedId.get(), account.get().name()));
			Optional<Integer> movedActions = migrateLedger(source, runtime, language, account.get(), licensed);
			if (movedActions.isEmpty()) {
				return 0;
			}
			PlayerFilesMigration.MovedFiles movedFiles = plan.execute();
			if (movedFiles.backedUp() > 0) {
				source.sendSuccess(() -> Message.MIGRATION_BACKED_UP.text(language, backupDirectory), true);
			}
			runtime.store().deleteAccount(name);
			runtime.ipSessions().revoke(PlayerNames.key(name));
			if (playerList.getWhiteList().isWhiteListed(unlicensed)) {
				playerList.getWhiteList().add(new UserWhiteListEntry(licensed));
				playerList.getWhiteList().remove(unlicensed);
			}
			Dualgate.LOGGER.info("Migrated {} from {} to {}: {} files", name, account.get().id(), licensedId.get(), movedFiles.migrated());
			source.sendSuccess(() -> Message.MIGRATED.text(language, name, licensedId.get(), movedFiles.migrated()), true);
			movedActions.filter(count -> count > 0).ifPresent(count -> source.sendSuccess(() -> Message.LEDGER_MIGRATED.text(language, count), true));
			return movedFiles.migrated();
		} catch (PlayerFilesMigration.TargetFilesExistException exception) {
			source.sendFailure(Message.MIGRATION_TARGET_EXISTS.text(language, exception.target().getFileName()));
			return 0;
		} catch (IOException exception) {
			Dualgate.LOGGER.error("Migration of {} failed", name, exception);
			source.sendFailure(Message.INTERNAL_ERROR.text(language));
			return 0;
		}
	}

	private static Optional<Integer> migrateLedger(CommandSourceStack source, DualgateRuntime runtime, Language language, UnlicensedAccount account, NameAndId licensed) {
		String ledgerDatabasePath = runtime.config().ledgerDatabasePath();
		if (ledgerDatabasePath.isBlank()) {
			return Optional.of(0);
		}
		Path databaseFile = runtime.server().getServerDirectory().resolve(ledgerDatabasePath);
		try {
			return Optional.of(new LedgerDatabaseMigration(databaseFile).migrate(account.id(), licensed.id(), licensed.name()));
		} catch (LedgerDatabaseMigration.LedgerMigrationException exception) {
			Dualgate.LOGGER.error("Ledger migration of {} failed", account.name(), exception);
			source.sendFailure(Message.LEDGER_FAILED.text(language, exception.getMessage()));
			return Optional.empty();
		}
	}

	private static int revokeSession(CommandSourceStack source, DualgateRuntime runtime, String name) {
		Language language = runtime.languageOf(source);
		if (!runtime.ipSessions().revoke(PlayerNames.key(name))) {
			source.sendFailure(Message.NO_SESSION.text(language, name));
			return 0;
		}
		source.sendSuccess(() -> Message.SESSION_REVOKED.text(language, name), true);
		return 1;
	}

	private static int list(CommandSourceStack source, DualgateRuntime runtime) {
		Language language = runtime.languageOf(source);
		List<String> accountNames = runtime.store().accounts().stream().map(UnlicensedAccount::name).toList();
		List<String> allowedNames = runtime.store().allowedNames();
		source.sendSuccess(() -> Message.ACCOUNT_LIST.text(language, accountNames.size(), joined(accountNames, language)), false);
		source.sendSuccess(() -> Message.ALLOWLIST.text(language, allowedNames.size(), joined(allowedNames, language)), false);
		return accountNames.size();
	}

	private static int reload(CommandSourceStack source, DualgateRuntime runtime) {
		try {
			runtime.reloadConfig();
			source.sendSuccess(() -> Message.CONFIG_RELOADED.text(runtime.languageOf(source)), true);
			return 1;
		} catch (InvalidConfigException exception) {
			source.sendFailure(Message.CONFIG_RELOAD_FAILED.text(runtime.languageOf(source), exception.getMessage()));
			return 0;
		}
	}

	private static String joined(List<String> names, Language language) {
		return names.isEmpty() ? Message.EMPTY_LIST.format(language) : String.join(", ", names);
	}

	@FunctionalInterface
	private interface NameAction {
		int run(CommandSourceStack source, DualgateRuntime runtime, String name);
	}
}
