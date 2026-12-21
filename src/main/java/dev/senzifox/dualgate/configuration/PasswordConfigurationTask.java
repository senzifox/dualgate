package dev.senzifox.dualgate.configuration;

import com.mojang.authlib.GameProfile;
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
import dev.senzifox.dualgate.login.ConnectionSource;
import dev.senzifox.dualgate.login.UnlicensedLogin;
import dev.senzifox.dualgate.login.UnlicensedProfiles;

import dev.senzifox.dualgate.storage.UnlicensedAccount;
import dev.senzifox.dualgate.text.Message;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.core.Holder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundClearDialogPacket;
import net.minecraft.network.protocol.common.ClientboundShowDialogPacket;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.network.ConfigurationTask;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;

public final class PasswordConfigurationTask implements ConfigurationTask {
	public static final ConfigurationTask.Type TYPE = new ConfigurationTask.Type("dualgate:password");
	private static final int DIALOG_CLEAR_TICKS = 20;
	private static final int CLIENT_INFORMATION_WAIT_TICKS = 40;

	private final DualgateRuntime runtime;
	private final UnlicensedLogin login;
	private final ServerConfigurationPacketListenerImpl listener;
	private final Instant deadline;
	private Language language;
	private boolean isDialogShown;
	private int ticksWaitingForClientInformation;
	private boolean isChecking;
	private boolean isDisconnecting;
	private Optional<Component> pendingDisconnectReason = Optional.empty();
	private int ticksUntilDisconnect;
	private volatile boolean isAuthenticated;

	private PasswordConfigurationTask(DualgateRuntime runtime, UnlicensedLogin login, ServerConfigurationPacketListenerImpl listener) {
		this.runtime = runtime;
		this.login = login;
		this.listener = listener;
		this.language = runtime.language();
		this.deadline = Instant.now().plusSeconds(runtime.config().loginTimeoutSeconds());
	}

	public static void enqueueFor(ServerConfigurationPacketListenerImpl listener, DualgateRuntime runtime) {
		GameProfile profile = listener.getOwner();
		if (!runtime.server().usesAuthentication() || !UnlicensedProfiles.isUnlicensed(profile)) {
			return;
		}
		Optional<UnlicensedLogin> login = runtime.pendingLogins().find(profile.name())
			.filter(pending -> pending.isOn(((ConnectionSource) listener).dualgate$connection()))
			.filter(pending -> pending.task().isEmpty());
		if (login.isEmpty() && runtime.pendingLogins().find(profile.name()).isPresent()) {
			listener.disconnect(Message.LOGIN_REPLACED.text(runtime.language()));
			return;
		}
		if (login.isEmpty()) {
			Dualgate.LOGGER.error("{} reached configuration with an offline profile but without a pending login", profile.name());
			listener.disconnect(Message.INTERNAL_ERROR.text(runtime.language()));
			return;
		}
		if (hasOpenSession(runtime, login.get())) {
			login.get().markAuthenticated();
			Dualgate.LOGGER.info("{} joined with an ip session", profile.name());
			return;
		}
		PasswordConfigurationTask task = new PasswordConfigurationTask(runtime, login.get(), listener);
		login.get().attach(task);
		listener.addTask(task);
	}

	private static boolean hasOpenSession(DualgateRuntime runtime, UnlicensedLogin login) {
		return runtime.config().isIpSessionEnabled()
			&& runtime.store().findAccount(login.name()).isPresent()
			&& runtime.ipSessions().isOpen(PlayerNames.key(login.name()), login.address());
	}

	private void openSession() {
		DualgateConfig config = runtime.config();
		if (config.isIpSessionEnabled()) {
			runtime.ipSessions().open(PlayerNames.key(login.name()), login.address(), Duration.ofMinutes(config.sessionTtlMinutes()));
		}
	}

	public boolean isFor(ServerConfigurationPacketListenerImpl candidate) {
		return listener == candidate;
	}

	@Override
	public void start(Consumer<Packet<?>> sender) {
	}

	@Override
	public boolean tick() {
		showFirstDialogWhenLanguageIsKnown();
		if (pendingDisconnectReason.isPresent()) {
			if (--ticksUntilDisconnect <= 0) {
				listener.disconnect(pendingDisconnectReason.get());
				pendingDisconnectReason = Optional.empty();
			}
			return false;
		}
		if (isAuthenticated) {
			return true;
		}
		if (Instant.now().isAfter(deadline)) {
			disconnect(Message.LOGIN_TIMEOUT.text(language));
		}
		return false;
	}

	@Override
	public ConfigurationTask.Type type() {
		return TYPE;
	}

	public void submit(CompoundTag inputs) {
		if (isChecking || isAuthenticated || isDisconnecting) {
			return;
		}
		DualgateConfig config = runtime.config();
		String password = inputs.getStringOr(PasswordDialogs.PASSWORD_INPUT, "");
		Optional<UnlicensedAccount> account = runtime.store().findAccount(login.name());
		if (account.isPresent()) {
			checkPassword(account.get(), password, config);
		} else {
			register(password, inputs.getStringOr(PasswordDialogs.CONFIRMATION_INPUT, ""), config);
		}
	}

	public void cancel() {
		disconnect(Message.LOGIN_CANCELLED.text(language));
	}

	public void abort(Message reason) {
		disconnect(reason.text(language));
	}

	public void release() {
		runtime.pendingLogins().release(login);
	}

	private void register(String password, String confirmation, DualgateConfig config) {
		Optional<PasswordProblem> problem = PasswordRules.check(password, confirmation, config);
		if (problem.isPresent()) {
			showDialog(Optional.of(PasswordDialogs.describe(problem.get(), config, language)));
			return;
		}
		PasswordHasher hasher = runtime.passwordHasher();
		isChecking = true;
		runtime.hashAsync(() -> hasher.hash(password))
			.whenCompleteAsync((passwordHash, error) -> {
				isChecking = false;
				if (error != null) {
					fail(error);
					return;
				}
				if (isGone()) {
					return;
				}
				Instant now = Instant.now();
				String address = login.address().getHostAddress();
				runtime.store().saveAccount(new UnlicensedAccount(login.name(), UUIDUtil.createOfflinePlayerUUID(login.name()), passwordHash, now, now, address));
				runtime.store().disallow(login.name());
				Dualgate.LOGGER.info("{} registered a password", login.name());
				authenticate();
			}, runtime.server());
	}

	private void checkPassword(UnlicensedAccount account, String password, DualgateConfig config) {
		if (password.length() > DualgateConfig.PASSWORD_MAX_LENGTH) {
			rejectPassword(config);
			return;
		}
		PasswordHasher hasher = runtime.passwordHasher();
		isChecking = true;
		runtime.hashAsync(() -> hasher.matches(password, account.passwordHash()))
			.whenCompleteAsync((isMatch, error) -> {
				isChecking = false;
				if (error != null) {
					fail(error);
					return;
				}
				if (isMatch && isGone()) {
					return;
				}
				if (isMatch) {
					runtime.lockouts().clear(PlayerNames.key(login.name()), login.address());
					runtime.store().saveAccount(account.withLogin(Instant.now(), login.address().getHostAddress()));
					authenticate();
					return;
				}
				rejectPassword(config);
			}, runtime.server());
	}

	private void rejectPassword(DualgateConfig config) {
		Duration baseLockout = Duration.ofSeconds(config.lockoutSeconds());
		String nameKey = PlayerNames.key(login.name());
		LoginLockouts.Failure failure = runtime.lockouts().recordFailure(
			nameKey,
			login.address(),
			Duration.ofSeconds(config.failureWindowSeconds()),
			config.maxFailuresPerAddress()
		);
		if (failure.isAddressOverLimit()) {
			Dualgate.LOGGER.warn("{} made too many wrong passwords in {} seconds, locking the address", login.address().getHostAddress(), config.failureWindowSeconds());
			disconnectLocked(runtime.lockouts().lockAddress(login.address(), baseLockout));
			return;
		}
		if (failure.isNameOverLimit()) {
			Dualgate.LOGGER.warn("{} got too many wrong passwords in {} seconds, locking the name for unknown addresses", login.name(), config.failureWindowSeconds());
			disconnectLocked(runtime.lockouts().lockName(nameKey, baseLockout));
			return;
		}
		int attemptsLeft = config.maxLoginAttempts() - failure.attemptsForNameAndAddress();
		if (attemptsLeft > 0) {
			showDialog(Optional.of(Message.WRONG_PASSWORD.text(language, attemptsLeft)));
			return;
		}
		Dualgate.LOGGER.warn("{} entered a wrong password {} times", login.name(), failure.attemptsForNameAndAddress());
		disconnectLocked(runtime.lockouts().lock(nameKey, login.address(), baseLockout));
	}

	private void disconnectLocked(Duration lockout) {
		disconnect(lockout.isZero()
			? Message.WRONG_PASSWORD.text(language, 0)
			: Message.LOCKED_OUT.text(language, Math.max(1, lockout.toSeconds())));
	}

	private boolean isGone() {
		return isDisconnecting || !login.isConnected();
	}

	private void authenticate() {
		if (isDisconnecting) {
			return;
		}
		isAuthenticated = true;
		login.markAuthenticated();
		openSession();
		listener.send(ClientboundClearDialogPacket.INSTANCE);
	}

	private void fail(Throwable error) {
		if (DualgateRuntime.isHashingBusy(error)) {
			Dualgate.LOGGER.warn("Too many password checks are queued, turning away {}", login.name());
			disconnect(Message.SERVER_BUSY.text(language));
			return;
		}
		Dualgate.LOGGER.error("Password check of {} failed", login.name(), error);
		disconnect(Message.INTERNAL_ERROR.text(language));
	}

	private void disconnect(Component reason) {
		if (isDisconnecting) {
			return;
		}
		isDisconnecting = true;
		runtime.pendingLogins().release(login);
		listener.send(ClientboundClearDialogPacket.INSTANCE);
		pendingDisconnectReason = Optional.of(reason);
		ticksUntilDisconnect = DIALOG_CLEAR_TICKS;
	}

	private void showFirstDialogWhenLanguageIsKnown() {
		if (isDialogShown || isDisconnecting) {
			return;
		}
		Optional<ClientInformation> received = ((ClientInformationSource) listener).dualgate$receivedClientInformation();
		if (received.isEmpty() && ++ticksWaitingForClientInformation < CLIENT_INFORMATION_WAIT_TICKS) {
			return;
		}
		received.ifPresent(information -> language = runtime.languages().forClient(information.language()));
		isDialogShown = true;
		showDialog(Optional.empty());
	}

	private void showDialog(Optional<Component> problem) {
		boolean hasAccount = runtime.store().findAccount(login.name()).isPresent();
		Dialog dialog = hasAccount
			? PasswordDialogs.login(language, login.name(), problem)
			: PasswordDialogs.registration(language, login.name(), problem);
		listener.send(new ClientboundShowDialogPacket(Holder.direct(dialog)));
	}
}
