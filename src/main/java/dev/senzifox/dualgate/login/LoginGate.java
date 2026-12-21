package dev.senzifox.dualgate.login;

import dev.senzifox.dualgate.Dualgate;
import dev.senzifox.dualgate.DualgateRuntime;
import dev.senzifox.dualgate.PlayerNames;
import dev.senzifox.dualgate.config.DualgateConfig;
import dev.senzifox.dualgate.text.Language;
import dev.senzifox.dualgate.config.UnlicensedRegistration;
import dev.senzifox.dualgate.license.LicenseVerdict;
import dev.senzifox.dualgate.license.MojangProfileLookup;
import dev.senzifox.dualgate.storage.UnlicensedAccount;
import dev.senzifox.dualgate.text.Message;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.Connection;

public final class LoginGate {
	private static final LoginRoute LICENSED = new LoginRoute.Licensed();
	private static final LoginRoute UNLICENSED = new LoginRoute.Unlicensed();

	private final DualgateRuntime runtime;
	private final MojangProfileLookup lookup = new MojangProfileLookup();
	private final LookupThrottle throttle = new LookupThrottle();
	private final Map<String, Instant> unlicensedUntilByKey = new ConcurrentHashMap<>();
	private final Map<String, CompletableFuture<LicenseVerdict>> lookupsInFlightByKey = new ConcurrentHashMap<>();

	public LoginGate(DualgateRuntime runtime) {
		this.runtime = runtime;
	}

	public CompletableFuture<LoginRoute> route(String name, Connection connection) {
		if (!PlayerNames.isAccountName(name)) {
			return CompletableFuture.completedFuture(rejected(Message.INVALID_NAME));
		}
		if (!(connection.getRemoteAddress() instanceof InetSocketAddress socketAddress)) {
			return CompletableFuture.completedFuture(LICENSED);
		}
		if (runtime.store().isKnownLicensed(name)) {
			return CompletableFuture.completedFuture(LICENSED);
		}
		InetAddress address = socketAddress.getAddress();
		String key = PlayerNames.key(name);
		if (isCachedUnlicensed(key)) {
			return CompletableFuture.supplyAsync(() -> routeUnlicensed(name, address, connection), runtime.server());
		}
		if (!lookupsInFlightByKey.containsKey(key) && !throttle.tryAcquire(address)) {
			return CompletableFuture.completedFuture(rejected(Message.TOO_MANY_LOOKUPS));
		}
		return licenseVerdict(name, key).thenApplyAsync(verdict -> decide(name, address, connection, verdict), runtime.server());
	}

	private boolean isCachedUnlicensed(String key) {
		Instant until = unlicensedUntilByKey.get(key);
		if (until == null) {
			return false;
		}
		if (Instant.now().isBefore(until)) {
			return true;
		}
		unlicensedUntilByKey.remove(key, until);
		return false;
	}

	private CompletableFuture<LicenseVerdict> licenseVerdict(String name, String key) {
		CompletableFuture<LicenseVerdict> created = new CompletableFuture<>();
		CompletableFuture<LicenseVerdict> existing = lookupsInFlightByKey.putIfAbsent(key, created);
		if (existing != null) {
			return existing;
		}
		lookup.lookup(name).whenComplete((verdict, error) -> {
			lookupsInFlightByKey.remove(key, created);
			created.complete(error != null ? new LicenseVerdict.Unavailable(error.toString()) : verdict);
		});
		return created;
	}

	private LoginRoute decide(String name, InetAddress address, Connection connection, LicenseVerdict verdict) {
		return switch (verdict) {
			case LicenseVerdict.Licensed licensed -> {
				runtime.store().rememberLicensed(name, licensed.id());
				if (runtime.store().findAccount(name).isPresent()) {
					Dualgate.LOGGER.warn("{} is now a licensed name, the unlicensed account with this name can no longer join", name);
				}
				yield LICENSED;
			}
			case LicenseVerdict.Unlicensed ignored -> {
				int ttlMinutes = runtime.config().licenseCacheTtlMinutes();
				if (ttlMinutes > 0) {
					unlicensedUntilByKey.put(PlayerNames.key(name), Instant.now().plus(Duration.ofMinutes(ttlMinutes)));
				}
				yield routeUnlicensed(name, address, connection);
			}
			case LicenseVerdict.Unavailable unavailable -> {
				if (runtime.store().findAccount(name).isEmpty()) {
					Dualgate.LOGGER.warn("Could not check whether {} is licensed ({}), rejecting the new name", name, unavailable.reason());
					yield rejected(Message.LICENSE_CHECK_UNAVAILABLE);
				}
				Dualgate.LOGGER.warn("Could not check whether {} is licensed ({}), letting the existing account log in with a password", name, unavailable.reason());
				yield routeUnlicensed(name, address, connection);
			}
		};
	}

	private LoginRoute routeUnlicensed(String name, InetAddress address, Connection connection) {
		DualgateConfig config = runtime.config();
		if (!config.allowUnlicensed()) {
			return rejected(Message.UNLICENSED_DISABLED);
		}
		Optional<UnlicensedAccount> account = runtime.store().findAccount(name);
		Optional<Duration> lockout = runtime.lockouts().remaining(PlayerNames.key(name), address, isTrustedAddress(account, address));
		if (lockout.isPresent()) {
			return rejected(Message.LOCKED_OUT, Math.max(1, lockout.get().toSeconds()));
		}
		Optional<String> expectedName = account.map(UnlicensedAccount::name)
			.or(() -> config.unlicensedRegistration() == UnlicensedRegistration.OPEN ? Optional.of(name) : runtime.store().findAllowedName(name));
		if (expectedName.isEmpty()) {
			return rejected(Message.NOT_ALLOWED, name);
		}
		if (!expectedName.get().equals(name)) {
			return rejected(Message.NAME_CASE_MISMATCH, expectedName.get());
		}
		if (runtime.server().getPlayerList().getPlayer(UUIDUtil.createOfflinePlayerUUID(name)) != null) {
			return rejected(Message.ALREADY_ONLINE);
		}
		PendingLogins.Reservation reservation = runtime.pendingLogins().reserve(new UnlicensedLogin(name, address, connection));
		if (!reservation.isReserved()) {
			return rejected(Message.ALREADY_LOGGING_IN);
		}
		reservation.replaced().ifPresent(this::disconnectReplaced);
		return UNLICENSED;
	}

	private void disconnectReplaced(UnlicensedLogin replaced) {
		Dualgate.LOGGER.info("{} started a new login from the same address, dropping the stalled one", replaced.name());
		replaced.task().ifPresentOrElse(
			task -> task.abort(Message.LOGIN_REPLACED),
			() -> replaced.disconnect(Message.LOGIN_REPLACED.text(runtime.language()))
		);
	}

	private boolean isTrustedAddress(Optional<UnlicensedAccount> account, InetAddress address) {
		return account.isPresent() && (address.getHostAddress().equals(account.get().lastAddress())
			|| runtime.ipSessions().isOpen(PlayerNames.key(account.get().name()), address));
	}

	private LoginRoute rejected(Message message, Object... arguments) {
		Language language = runtime.language();
		return new LoginRoute.Rejected(message.text(language, arguments));
	}
}
