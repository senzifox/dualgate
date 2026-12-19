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
		assertTrue(lockouts.remaining("alice", home).isPresent());
		assertFalse(lockouts.remaining("alice", address("203.0.113.6")).isPresent());
		assertFalse(lockouts.remaining("bob", home).isPresent());
		clock.advance(Duration.ofMinutes(5));
		assertFalse(lockouts.remaining("alice", home).isPresent());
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
		assertFalse(lockouts.recordFailure(attacker, window, 3));
		assertFalse(lockouts.recordFailure(attacker, window, 3));
		assertTrue(lockouts.recordFailure(attacker, window, 3));
		clock.advance(Duration.ofMinutes(11));
		assertFalse(lockouts.recordFailure(attacker, window, 3));
	}

	@Test
	void addressLockCoversEveryName() throws Exception {
		LoginLockouts lockouts = new LoginLockouts(new MutableClock());
		InetAddress attacker = address("198.51.100.7");
		lockouts.lockAddress(attacker, Duration.ofMinutes(5));
		assertTrue(lockouts.remaining("alice", attacker).isPresent());
		assertTrue(lockouts.remaining("bob", attacker).isPresent());
		assertFalse(lockouts.remaining("alice", address("203.0.113.5")).isPresent());
	}

	@Test
	void zeroBaseDurationDisablesLocking() throws Exception {
		LoginLockouts lockouts = new LoginLockouts(new MutableClock());
		InetAddress home = address("203.0.113.5");
		assertEquals(Duration.ZERO, lockouts.lock("alice", home, Duration.ZERO));
		assertFalse(lockouts.remaining("alice", home).isPresent());
	}
}
