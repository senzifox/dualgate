package dev.senzifox.dualgate.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.senzifox.dualgate.Dualgate;
import dev.senzifox.dualgate.DualgateRuntime;
import dev.senzifox.dualgate.PlayerNames;
import dev.senzifox.dualgate.config.DualgateConfig;
import dev.senzifox.dualgate.text.Language;
import dev.senzifox.dualgate.credential.LoginLockouts;
import dev.senzifox.dualgate.credential.PasswordHasher;
import dev.senzifox.dualgate.credential.PasswordRules;
import dev.senzifox.dualgate.credential.PasswordRules.PasswordProblem;
import dev.senzifox.dualgate.dialog.PasswordDialogs;
import dev.senzifox.dualgate.login.UnlicensedProfiles;
import dev.senzifox.dualgate.storage.UnlicensedAccount;
import dev.senzifox.dualgate.text.Message;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.Optional;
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
		if (!UnlicensedProfiles.isUnlicensed(player.getGameProfile()) || account.isEmpty()
			|| !(player.connection.getRemoteAddress() instanceof InetSocketAddress socketAddress)) {
			return;
		}
		InetAddress address = socketAddress.getAddress();
		DualgateConfig config = runtime.config();
		Language language = runtime.languageOf(player);
		Optional<Duration> lockout = runtime.lockouts().remaining(PlayerNames.key(name), address, true);
		if (lockout.isPresent()) {
			openDialog(runtime, player, Optional.of(Message.LOCKED_OUT.text(language, Math.max(1, lockout.get().toSeconds()))));
			return;
		}
		String currentPassword = inputs.getStringOr(PasswordDialogs.CURRENT_PASSWORD_INPUT, "");
		String newPassword = inputs.getStringOr(PasswordDialogs.PASSWORD_INPUT, "");
		Optional<PasswordProblem> problem = PasswordRules.check(newPassword, inputs.getStringOr(PasswordDialogs.CONFIRMATION_INPUT, ""), config);
		if (problem.isPresent()) {
			openDialog(runtime, player, Optional.of(PasswordDialogs.describe(problem.get(), config, language)));
			return;
		}
		if (currentPassword.length() > DualgateConfig.PASSWORD_MAX_LENGTH) {
			rejectCurrentPassword(runtime, player, address, config);
			return;
		}
		if (!runtime.playersChangingPassword().add(player.getUUID())) {
			return;
		}
		PasswordHasher hasher = runtime.passwordHasher();
		String currentHash = account.get().passwordHash();
		runtime.hashAsync(
			() -> hasher.matches(currentPassword, currentHash) ? Optional.of(hasher.hash(newPassword)) : Optional.<String>empty()
		).whenCompleteAsync((newHash, error) -> {
			runtime.playersChangingPassword().remove(player.getUUID());
			if (error != null) {
				failChange(runtime, player, name, error);
				return;
			}
			if (newHash.isEmpty()) {
				rejectCurrentPassword(runtime, player, address, config);
				return;
			}
			Optional<UnlicensedAccount> stored = runtime.store().findAccount(name).filter(unchanged -> unchanged.passwordHash().equals(currentHash));
			if (stored.isEmpty()) {
				player.sendSystemMessage(Message.PASSWORD_CHANGE_FAILED.text(runtime.languageOf(player)).withStyle(ChatFormatting.RED));
				return;
			}
			runtime.store().saveAccount(stored.get().withPasswordHash(newHash.get()));
			runtime.lockouts().clear(PlayerNames.key(name), address);
			runtime.ipSessions().revoke(PlayerNames.key(name));
			Dualgate.LOGGER.info("{} changed their password", name);
			player.sendSystemMessage(Message.PASSWORD_CHANGED.text(runtime.languageOf(player)).withStyle(ChatFormatting.GREEN));
		}, runtime.server());
	}

	private static void rejectCurrentPassword(DualgateRuntime runtime, ServerPlayer player, InetAddress address, DualgateConfig config) {
		String nameKey = PlayerNames.key(player.getGameProfile().name());
		Language language = runtime.languageOf(player);
		Duration baseLockout = Duration.ofSeconds(config.lockoutSeconds());
		LoginLockouts.Failure failure = runtime.lockouts().recordFailure(nameKey, address, Duration.ofSeconds(config.failureWindowSeconds()), config.maxFailuresPerAddress());
		Optional<Duration> lockout = Optional.empty();
		if (failure.isAddressOverLimit()) {
			lockout = Optional.of(runtime.lockouts().lockAddress(address, baseLockout));
		} else if (failure.attemptsForNameAndAddress() >= config.maxLoginAttempts()) {
			Dualgate.LOGGER.warn("{} entered a wrong current password {} times", player.getGameProfile().name(), failure.attemptsForNameAndAddress());
			lockout = Optional.of(runtime.lockouts().lock(nameKey, address, baseLockout));
		}
		Component problem = lockout.filter(duration -> !duration.isZero())
			.map(duration -> Message.LOCKED_OUT.text(language, Math.max(1, duration.toSeconds())))
			.orElseGet(() -> Message.WRONG_CURRENT_PASSWORD.text(language));
		openDialog(runtime, player, Optional.of(problem));
	}

	private static void failChange(DualgateRuntime runtime, ServerPlayer player, String name, Throwable error) {
		Language language = runtime.languageOf(player);
		if (DualgateRuntime.isHashingBusy(error)) {
			player.sendSystemMessage(Message.SERVER_BUSY.text(language).withStyle(ChatFormatting.RED));
			return;
		}
		Dualgate.LOGGER.error("Password change of {} failed", name, error);
		player.sendSystemMessage(Message.PASSWORD_CHANGE_FAILED.text(language).withStyle(ChatFormatting.RED));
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
