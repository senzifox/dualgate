package dev.senzifox.dualgate.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.senzifox.dualgate.Dualgate;
import dev.senzifox.dualgate.DualgateRuntime;
import dev.senzifox.dualgate.PlayerNames;
import dev.senzifox.dualgate.config.DualgateConfig;
import dev.senzifox.dualgate.text.Language;
import dev.senzifox.dualgate.credential.PasswordHasher;
import dev.senzifox.dualgate.credential.PasswordRules;
import dev.senzifox.dualgate.credential.PasswordRules.PasswordProblem;
import dev.senzifox.dualgate.dialog.PasswordDialogs;
import dev.senzifox.dualgate.login.UnlicensedProfiles;
import dev.senzifox.dualgate.storage.UnlicensedAccount;
import dev.senzifox.dualgate.text.Message;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class PasswordCommand {
	private PasswordCommand() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("password")
			.then(Commands.literal("change").executes(context -> openChangeDialog(context.getSource())))
			.then(Commands.literal("logout").executes(context -> logout(context.getSource()))));
	}

	public static void submitChange(DualgateRuntime runtime, ServerPlayer player, CompoundTag inputs) {
		String name = player.getGameProfile().name();
		Optional<UnlicensedAccount> account = runtime.store().findAccount(name);
		if (!UnlicensedProfiles.isUnlicensed(player.getGameProfile()) || account.isEmpty()) {
			return;
		}
		DualgateConfig config = runtime.config();
		String currentPassword = inputs.getStringOr(PasswordDialogs.CURRENT_PASSWORD_INPUT, "");
		String newPassword = inputs.getStringOr(PasswordDialogs.PASSWORD_INPUT, "");
		Optional<PasswordProblem> problem = PasswordRules.check(newPassword, inputs.getStringOr(PasswordDialogs.CONFIRMATION_INPUT, ""), config);
		if (problem.isPresent()) {
			openDialog(runtime, player, Optional.of(PasswordDialogs.describe(problem.get(), config, runtime.languageOf(player))));
			return;
		}
		PasswordHasher hasher = runtime.passwordHasher();
		String currentHash = account.get().passwordHash();
		CompletableFuture.supplyAsync(
			() -> hasher.matches(currentPassword, currentHash) ? Optional.of(hasher.hash(newPassword)) : Optional.<String>empty(),
			runtime.hashingExecutor()
		).whenCompleteAsync((newHash, error) -> {
			if (error != null) {
				Dualgate.LOGGER.error("Password change of {} failed", name, error);
				player.sendSystemMessage(Message.PASSWORD_CHANGE_FAILED.text(runtime.languageOf(player)).withStyle(ChatFormatting.RED));
				return;
			}
			if (newHash.isEmpty()) {
				openDialog(runtime, player, Optional.of(Message.WRONG_CURRENT_PASSWORD.text(runtime.languageOf(player))));
				return;
			}
			runtime.store().findAccount(name).ifPresent(stored -> runtime.store().saveAccount(stored.withPasswordHash(newHash.get())));
			runtime.ipSessions().revoke(PlayerNames.key(name));
			Dualgate.LOGGER.info("{} changed their password", name);
			player.sendSystemMessage(Message.PASSWORD_CHANGED.text(runtime.languageOf(player)).withStyle(ChatFormatting.GREEN));
		}, runtime.server());
	}

	private static int openChangeDialog(CommandSourceStack source) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		Optional<DualgateRuntime> runtime = Dualgate.runtime();
		if (runtime.isEmpty()) {
			return 0;
		}
		if (!UnlicensedProfiles.isUnlicensed(player.getGameProfile()) || runtime.get().store().findAccount(player.getGameProfile().name()).isEmpty()) {
			source.sendFailure(Message.ONLY_UNLICENSED_HAVE_PASSWORDS.text(runtime.get().languageOf(player)));
			return 0;
		}
		openDialog(runtime.get(), player, Optional.empty());
		return 1;
	}

	private static int logout(CommandSourceStack source) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		Optional<DualgateRuntime> runtime = Dualgate.runtime();
		if (runtime.isEmpty()) {
			return 0;
		}
		Language language = runtime.get().languageOf(player);
		if (!UnlicensedProfiles.isUnlicensed(player.getGameProfile()) || runtime.get().store().findAccount(player.getGameProfile().name()).isEmpty()) {
			source.sendFailure(Message.ONLY_UNLICENSED_HAVE_PASSWORDS.text(language));
			return 0;
		}
		runtime.get().ipSessions().revoke(PlayerNames.key(player.getGameProfile().name()));
		player.connection.disconnect(Message.LOGGED_OUT.text(language));
		return 1;
	}

	private static void openDialog(DualgateRuntime runtime, ServerPlayer player, Optional<Component> problem) {
		player.openDialog(Holder.direct(PasswordDialogs.passwordChange(runtime.languageOf(player), problem)));
	}
}
