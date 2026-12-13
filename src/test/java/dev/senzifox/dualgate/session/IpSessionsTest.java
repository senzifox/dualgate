package dev.senzifox.dualgate.session;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetAddress;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class IpSessionsTest {
	private static final InetAddress HOME = address("203.0.113.5");
	private static final InetAddress OTHER = address("203.0.113.6");

	private static InetAddress address(String text) {
		try {
			return InetAddress.getByName(text);
		} catch (Exception exception) {
			throw new IllegalStateException(exception);
		}
	}

	private static final class MutableClock extends Clock {
		private Instant now = Instant.parse("2026-12-19T12:00:00Z");

		void advance(Duration duration) {
			now = now.plus(duration);
		}

		@Override
		public java.time.ZoneId getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(java.time.ZoneId zone) {
			return this;
		}

		@Override
		public Instant instant() {
			return now;
		}
	}

	@Test
	void acceptsSameAddressBeforeExpiry() {
		MutableClock clock = new MutableClock();
		IpSessions sessions = new IpSessions(clock);
		sessions.open("alice", HOME, Duration.ofHours(1));
		clock.advance(Duration.ofMinutes(59));
		assertTrue(sessions.isOpen("alice", HOME));
	}

	@Test
	void rejectsOtherAddress() {
		IpSessions sessions = new IpSessions(new MutableClock());
		sessions.open("alice", HOME, Duration.ofHours(1));
		assertFalse(sessions.isOpen("alice", OTHER));
	}

	@Test
	void rejectsAfterExpiry() {
		MutableClock clock = new MutableClock();
		IpSessions sessions = new IpSessions(clock);
		sessions.open("alice", HOME, Duration.ofHours(1));
		clock.advance(Duration.ofHours(1));
		assertFalse(sessions.isOpen("alice", HOME));
	}

	@Test
	void rejectsAfterRevoke() {
		IpSessions sessions = new IpSessions(new MutableClock());
		sessions.open("alice", HOME, Duration.ofHours(1));
		assertTrue(sessions.revoke("alice"));
		assertFalse(sessions.isOpen("alice", HOME));
		assertFalse(sessions.revoke("alice"));
	}
}
