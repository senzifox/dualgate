package dev.senzifox.dualgate.credential;

import java.net.InetAddress;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public final class LoginLockouts {
	private final Map<String, Instant> lockedUntil = new ConcurrentHashMap<>();

	public void lock(String nameKey, InetAddress address, Duration duration) {
		if (!duration.isZero()) {
			lockedUntil.put(lockKey(nameKey, address), Instant.now().plus(duration));
		}
	}

	public Optional<Duration> remaining(String nameKey, InetAddress address) {
		String key = lockKey(nameKey, address);
		Instant until = lockedUntil.get(key);
		if (until == null) {
			return Optional.empty();
		}
		Duration remaining = Duration.between(Instant.now(), until);
		if (remaining.isNegative() || remaining.isZero()) {
			lockedUntil.remove(key, until);
			return Optional.empty();
		}
		return Optional.of(remaining);
	}

	private static String lockKey(String nameKey, InetAddress address) {
		return nameKey + "|" + address.getHostAddress();
	}
}
