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
	private static final String ANY = "*";
	private static final Duration PURGE_INTERVAL = Duration.ofMinutes(1);

	private record Strikes(int count, Instant lastAt) {
	}

	public record Failure(int attemptsForNameAndAddress, boolean isAddressOverLimit, boolean isNameOverLimit) {
	}

	private final Clock clock;
	private final Map<String, Instant> lockedUntilByKey = new ConcurrentHashMap<>();
	private final Map<String, Strikes> strikesByKey = new ConcurrentHashMap<>();
	private final Map<String, Deque<Instant>> failuresByKey = new ConcurrentHashMap<>();
	private volatile Instant nextPurgeAt = Instant.MIN;

	public LoginLockouts() {
		this(Clock.systemUTC());
	}

	public LoginLockouts(Clock clock) {
		this.clock = clock;
	}

	public Failure recordFailure(String nameKey, InetAddress address, Duration window, int maxFailures) {
		Instant now = clock.instant();
		purgeExpired(now, window);
		int attemptsForNameAndAddress = record(key(nameKey, address), now, window);
		int failuresForAddress = record(key(ANY, address), now, window);
		int failuresForName = record(nameKey + "|" + ANY, now, window);
		return new Failure(attemptsForNameAndAddress, failuresForAddress >= maxFailures, failuresForName >= maxFailures);
	}

	public Duration lock(String nameKey, InetAddress address, Duration baseDuration) {
		failuresByKey.remove(key(nameKey, address));
		return lock(key(nameKey, address), baseDuration);
	}

	public Duration lockAddress(InetAddress address, Duration baseDuration) {
		return lock(key(ANY, address), baseDuration);
	}

	public Duration lockName(String nameKey, Duration baseDuration) {
		failuresByKey.remove(nameKey + "|" + ANY);
		return lock(nameKey + "|" + ANY, baseDuration);
	}

	public Optional<Duration> remaining(String nameKey, InetAddress address, boolean isTrustedAddress) {
		Optional<Duration> longest = longer(remaining(key(nameKey, address)), remaining(key(ANY, address)));
		return isTrustedAddress ? longest : longer(longest, remaining(nameKey + "|" + ANY));
	}

	public void clear(String nameKey, InetAddress address) {
		strikesByKey.remove(key(nameKey, address));
		failuresByKey.remove(key(nameKey, address));
	}

	private void purgeExpired(Instant now, Duration window) {
		if (now.isBefore(nextPurgeAt)) {
			return;
		}
		nextPurgeAt = now.plus(PURGE_INTERVAL);
		lockedUntilByKey.values().removeIf(until -> !until.isAfter(now));
		strikesByKey.values().removeIf(strikes -> Duration.between(strikes.lastAt(), now).compareTo(MAX_LOCKOUT) >= 0);
		for (String key : failuresByKey.keySet()) {
			failuresByKey.computeIfPresent(key, (ignored, failures) ->
				failures.isEmpty() || Duration.between(failures.peekLast(), now).compareTo(window) > 0 ? null : failures);
		}
	}

	private int record(String key, Instant now, Duration window) {
		int[] count = new int[1];
		failuresByKey.compute(key, (ignored, existing) -> {
			Deque<Instant> failures = existing == null ? new ArrayDeque<>() : existing;
			failures.addLast(now);
			while (Duration.between(failures.peekFirst(), now).compareTo(window) > 0) {
				failures.removeFirst();
			}
			count[0] = failures.size();
			return failures;
		});
		return count[0];
	}

	private Duration lock(String key, Duration baseDuration) {
		if (baseDuration.isZero()) {
			return Duration.ZERO;
		}
		Instant now = clock.instant();
		Strikes previous = strikesByKey.get(key);
		int count = previous != null && Duration.between(previous.lastAt(), now).compareTo(MAX_LOCKOUT) < 0 ? previous.count() + 1 : 1;
		strikesByKey.put(key, new Strikes(count, now));
		Duration duration = escalated(baseDuration, count);
		lockedUntilByKey.put(key, now.plus(duration));
		return duration;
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

	private static Optional<Duration> longer(Optional<Duration> first, Optional<Duration> second) {
		if (first.isPresent() && second.isPresent()) {
			return first.get().compareTo(second.get()) >= 0 ? first : second;
		}
		return first.or(() -> second);
	}

	private static String key(String nameKey, InetAddress address) {
		return nameKey + "|" + address.getHostAddress();
	}

	private static Duration escalated(Duration baseDuration, int count) {
		Duration duration = baseDuration;
		for (int step = 1; step < count && duration.compareTo(MAX_LOCKOUT) < 0; step++) {
			duration = duration.multipliedBy(2);
		}
		return duration.compareTo(MAX_LOCKOUT) > 0 ? MAX_LOCKOUT : duration;
	}
}
