package dev.senzifox.dualgate.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import dev.senzifox.dualgate.Dualgate;
import dev.senzifox.dualgate.DualgateRuntime;
import dev.senzifox.dualgate.PlayerNames;
import dev.senzifox.dualgate.config.InvalidConfigException;
import dev.senzifox.dualgate.config.Language;
import dev.senzifox.dualgate.storage.AccountStore;
import dev.senzifox.dualgate.storage.UnlicensedAccount;
import dev.senzifox.dualgate.text.Message;
import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.PlayerList;
import net.minecraft.server.players.UserWhiteListEntry;

public final class DualgateCommand {
	private static final String NAME_ARGUMENT = "name";

	private DualgateCommand() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("dualgate")
			.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_ADMINS))
			.then(nameCommand("allow", DualgateCommand::allow))
			.then(nameCommand("disallow", DualgateCommand::disallow))
			.then(nameCommand("reset", DualgateCommand::reset))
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
					source.sendFailure(Message.INVALID_NAME.text(runtime.language()));
					return 0;
				}
				return action.run(source, runtime, name);
			})));
	}

	private static int withRuntime(CommandContext<CommandSourceStack> context, BiFunction<CommandSourceStack, DualgateRuntime, Integer> command) {
		return Dualgate.runtime().map(runtime -> command.apply(context.getSource(), runtime)).orElse(0);
	}

	private static int allow(CommandSourceStack source, DualgateRuntime runtime, String name) {
		Language language = runtime.language();
		AccountStore store = runtime.store();
		if (store.isKnownLicensed(name)) {
			source.sendFailure(Message.LICENSED_NAME.text(language, name));
			return 0;
		}
		if (store.findAccount(name).isPresent()) {
			source.sendFailure(Message.ALREADY_REGISTERED.text(language, name));
			return 0;
		}
		boolean isNewlyAllowed = store.allow(name);
		PlayerList playerList = runtime.server().getPlayerList();
		if (playerList.isUsingWhitelist()) {
			playerList.getWhiteList().add(new UserWhiteListEntry(NameAndId.createOffline(name)));
		}
		Message message = isNewlyAllowed ? Message.ALLOWED : Message.ALREADY_ALLOWED;
		source.sendSuccess(() -> message.text(language, name), isNewlyAllowed);
		return 1;
	}

	private static int disallow(CommandSourceStack source, DualgateRuntime runtime, String name) {
		Language language = runtime.language();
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
		Language language = runtime.language();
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

	private static int revokeSession(CommandSourceStack source, DualgateRuntime runtime, String name) {
		Language language = runtime.language();
		if (!runtime.ipSessions().revoke(PlayerNames.key(name))) {
			source.sendFailure(Message.NO_SESSION.text(language, name));
			return 0;
		}
		source.sendSuccess(() -> Message.SESSION_REVOKED.text(language, name), true);
		return 1;
	}

	private static int list(CommandSourceStack source, DualgateRuntime runtime) {
		Language language = runtime.language();
		List<String> accountNames = runtime.store().accounts().stream().map(UnlicensedAccount::name).toList();
		List<String> allowedNames = runtime.store().allowedNames();
		source.sendSuccess(() -> Message.ACCOUNT_LIST.text(language, accountNames.size(), joined(accountNames, language)), false);
		source.sendSuccess(() -> Message.ALLOWLIST.text(language, allowedNames.size(), joined(allowedNames, language)), false);
		return accountNames.size();
	}

	private static int reload(CommandSourceStack source, DualgateRuntime runtime) {
		try {
			runtime.reloadConfig();
			source.sendSuccess(() -> Message.CONFIG_RELOADED.text(runtime.language()), true);
			return 1;
		} catch (InvalidConfigException exception) {
			source.sendFailure(Message.CONFIG_RELOAD_FAILED.text(runtime.language(), exception.getMessage()));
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
