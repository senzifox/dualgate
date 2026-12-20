package dev.senzifox.dualgate.credential;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetAddress;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class LoginLockoutsTest {
	private static final class MutableClock extends Clock {
		private Instant now = Instant.parse("2026-12-19T12:00:00Z");

		void advance(Duration duration) {
			now = now.plus(duration);
		}

		@Override
		public ZoneId getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return this;
		}

		@Override
		public Instant instant() {
			return now;
		}
	}

	private static InetAddress address(String text) throws Exception {
		return InetAddress.getByName(text);
	}

	@Test
	void lockExpiresAfterItsDuration() throws Exception {
		MutableClock clock = new MutableClock();
		LoginLockouts lockouts = new LoginLockouts(clock);
		InetAddress home = address("203.0.113.5");
		lockouts.lock("alice", home, Duration.ofMinutes(5));
		assertTrue(lockouts.remaining("alice", home, false).isPresent());
		assertFalse(lockouts.remaining("alice", address("203.0.113.6"), false).isPresent());
		assertFalse(lockouts.remaining("bob", home, false).isPresent());
		clock.advance(Duration.ofMinutes(5));
		assertFalse(lockouts.remaining("alice", home, false).isPresent());
	}

	@Test
	void repeatedLocksDoubleTheDurationUntilTheCap() throws Exception {
		MutableClock clock = new MutableClock();
		LoginLockouts lockouts = new LoginLockouts(clock);
		InetAddress home = address("203.0.113.5");
		assertEquals(Duration.ofMinutes(5), lockouts.lock("alice", home, Duration.ofMinutes(5)));
		clock.advance(Duration.ofMinutes(6));
		assertEquals(Duration.ofMinutes(10), lockouts.lock("alice", home, Duration.ofMinutes(5)));
		clock.advance(Duration.ofMinutes(11));
		assertEquals(Duration.ofMinutes(20), lockouts.lock("alice", home, Duration.ofMinutes(5)));
		for (int index = 0; index < 20; index++) {
			clock.advance(Duration.ofDays(1).minusMinutes(1));
			lockouts.lock("alice", home, Duration.ofMinutes(5));
		}
		assertEquals(LoginLockouts.MAX_LOCKOUT, lockouts.lock("alice", home, Duration.ofHours(20)));
	}

	@Test
	void clearingForgetsTheStrikes() throws Exception {
		MutableClock clock = new MutableClock();
		LoginLockouts lockouts = new LoginLockouts(clock);
		InetAddress home = address("203.0.113.5");
		lockouts.lock("alice", home, Duration.ofMinutes(5));
		clock.advance(Duration.ofMinutes(6));
		lockouts.clear("alice", home);
		assertEquals(Duration.ofMinutes(5), lockouts.lock("alice", home, Duration.ofMinutes(5)));
	}

	@Test
	void addressFailuresAcrossNamesReachTheLimitInsideTheWindow() throws Exception {
		MutableClock clock = new MutableClock();
		LoginLockouts lockouts = new LoginLockouts(clock);
		InetAddress attacker = address("198.51.100.7");
		Duration window = Duration.ofMinutes(10);
		assertFalse(lockouts.recordFailure("alice", attacker, window, 3).isAddressOverLimit());
		assertFalse(lockouts.recordFailure("bob", attacker, window, 3).isAddressOverLimit());
		assertTrue(lockouts.recordFailure("carol", attacker, window, 3).isAddressOverLimit());
		clock.advance(Duration.ofMinutes(11));
		assertFalse(lockouts.recordFailure("dave", attacker, window, 3).isAddressOverLimit());
	}

	@Test
	void attemptsForNameAndAddressSurviveReconnecting() throws Exception {
		MutableClock clock = new MutableClock();
		LoginLockouts lockouts = new LoginLockouts(clock);
		InetAddress home = address("203.0.113.5");
		Duration window = Duration.ofMinutes(10);
		assertEquals(1, lockouts.recordFailure("alice", home, window, 10).attemptsForNameAndAddress());
		assertEquals(2, lockouts.recordFailure("alice", home, window, 10).attemptsForNameAndAddress());
		assertEquals(1, lockouts.recordFailure("alice", address("203.0.113.6"), window, 10).attemptsForNameAndAddress());
		assertEquals(3, lockouts.recordFailure("alice", home, window, 10).attemptsForNameAndAddress());
		lockouts.lock("alice", home, Duration.ofMinutes(5));
		clock.advance(Duration.ofMinutes(6));
		assertEquals(1, lockouts.recordFailure("alice", home, window, 10).attemptsForNameAndAddress());
	}

	@Test
	void clearingForgetsTheAttempts() throws Exception {
		LoginLockouts lockouts = new LoginLockouts(new MutableClock());
		InetAddress home = address("203.0.113.5");
		lockouts.recordFailure("alice", home, Duration.ofMinutes(10), 10);
		lockouts.clear("alice", home);
		assertEquals(1, lockouts.recordFailure("alice", home, Duration.ofMinutes(10), 10).attemptsForNameAndAddress());
	}

	@Test
	void nameFailuresFromManyAddressesLockTheNameForUntrustedAddresses() throws Exception {
		LoginLockouts lockouts = new LoginLockouts(new MutableClock());
		Duration window = Duration.ofMinutes(10);
		assertFalse(lockouts.recordFailure("alice", address("198.51.100.1"), window, 3).isNameOverLimit());
		assertFalse(lockouts.recordFailure("alice", address("198.51.100.2"), window, 3).isNameOverLimit());
		assertTrue(lockouts.recordFailure("alice", address("198.51.100.3"), window, 3).isNameOverLimit());
		lockouts.lockName("alice", Duration.ofMinutes(5));
		assertTrue(lockouts.remaining("alice", address("198.51.100.9"), false).isPresent());
		assertFalse(lockouts.remaining("alice", address("203.0.113.5"), true).isPresent());
		assertFalse(lockouts.remaining("bob", address("198.51.100.9"), false).isPresent());
	}

	@Test
	void addressLockCoversEveryName() throws Exception {
		LoginLockouts lockouts = new LoginLockouts(new MutableClock());
		InetAddress attacker = address("198.51.100.7");
		lockouts.lockAddress(attacker, Duration.ofMinutes(5));
		assertTrue(lockouts.remaining("alice", attacker, false).isPresent());
		assertTrue(lockouts.remaining("bob", attacker, false).isPresent());
		assertFalse(lockouts.remaining("alice", address("203.0.113.5"), false).isPresent());
	}

	@Test
	void zeroBaseDurationDisablesLocking() throws Exception {
		LoginLockouts lockouts = new LoginLockouts(new MutableClock());
		InetAddress home = address("203.0.113.5");
		assertEquals(Duration.ZERO, lockouts.lock("alice", home, Duration.ZERO));
		assertFalse(lockouts.remaining("alice", home, false).isPresent());
	}
}
