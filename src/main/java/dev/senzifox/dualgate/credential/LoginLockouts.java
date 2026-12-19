package dev.senzifox.dualgate.credential;

import java.net.InetAddress;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public final class LoginLockouts {
	public static final Duration MAX_LOCKOUT = Duration.ofDays(1);

	private record Strikes(int count, Instant lastAt) {
	}

	private final Clock clock;
	private final Map<String, Instant> lockedUntilByKey = new ConcurrentHashMap<>();
	private final Map<String, Strikes> strikesByKey = new ConcurrentHashMap<>();
	private final Map<String, Deque<Instant>> failuresByAddress = new ConcurrentHashMap<>();

	public LoginLockouts() {
		this(Clock.systemUTC());
	}

	public LoginLockouts(Clock clock) {
		this.clock = clock;
	}

	public Duration lock(String nameKey, InetAddress address, Duration baseDuration) {
		if (baseDuration.isZero()) {
			return Duration.ZERO;
		}
		String key = nameKey + "|" + address.getHostAddress();
		Instant now = clock.instant();
		Strikes previous = strikesByKey.get(key);
		int count = previous != null && Duration.between(previous.lastAt(), now).compareTo(MAX_LOCKOUT) < 0 ? previous.count() + 1 : 1;
		strikesByKey.put(key, new Strikes(count, now));
		Duration duration = escalated(baseDuration, count);
		lockedUntilByKey.put(key, now.plus(duration));
		return duration;
	}

	public boolean recordFailure(InetAddress address, Duration window, int maxFailures) {
		Instant now = clock.instant();
		Deque<Instant> failures = failuresByAddress.computeIfAbsent(address.getHostAddress(), ignored -> new ArrayDeque<>());
		synchronized (failures) {
			failures.addLast(now);
			while (!failures.isEmpty() && Duration.between(failures.peekFirst(), now).compareTo(window) > 0) {
				failures.removeFirst();
			}
			return failures.size() >= maxFailures;
		}
	}

	public Duration lockAddress(InetAddress address, Duration baseDuration) {
		return lock("*", address, baseDuration);
	}

	public Optional<Duration> remaining(String nameKey, InetAddress address) {
		Optional<Duration> forName = remaining(nameKey + "|" + address.getHostAddress());
		Optional<Duration> forAddress = remaining("*|" + address.getHostAddress());
		if (forName.isPresent() && forAddress.isPresent()) {
			return forName.get().compareTo(forAddress.get()) >= 0 ? forName : forAddress;
		}
		return forName.or(() -> forAddress);
	}

	public void clear(String nameKey, InetAddress address) {
		strikesByKey.remove(nameKey + "|" + address.getHostAddress());
	}

	private Optional<Duration> remaining(String key) {
		Instant until = lockedUntilByKey.get(key);
		if (until == null) {
			return Optional.empty();
		}
		Duration remaining = Duration.between(clock.instant(), until);
		if (remaining.isNegative() || remaining.isZero()) {
			lockedUntilByKey.remove(key, until);
			return Optional.empty();
		}
		return Optional.of(remaining);
	}

	private static Duration escalated(Duration baseDuration, int count) {
		Duration duration = baseDuration;
		for (int step = 1; step < count && duration.compareTo(MAX_LOCKOUT) < 0; step++) {
			duration = duration.multipliedBy(2);
		}
		return duration.compareTo(MAX_LOCKOUT) > 0 ? MAX_LOCKOUT : duration;
	}
}
