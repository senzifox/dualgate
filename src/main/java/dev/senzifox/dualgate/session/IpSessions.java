package dev.senzifox.dualgate.session;

import java.net.InetAddress;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class IpSessions {
	private record Session(InetAddress address, Instant expiresAt) {
	}

	private final Clock clock;
	private final Map<String, Session> sessionsByNameKey = new ConcurrentHashMap<>();

	public IpSessions() {
		this(Clock.systemUTC());
	}

	public IpSessions(Clock clock) {
		this.clock = clock;
	}

	public void open(String nameKey, InetAddress address, Duration timeToLive) {
		sessionsByNameKey.put(nameKey, new Session(address, clock.instant().plus(timeToLive)));
	}

	public boolean isOpen(String nameKey, InetAddress address) {
		Session session = sessionsByNameKey.get(nameKey);
		if (session == null) {
			return false;
		}
		if (!clock.instant().isBefore(session.expiresAt())) {
			sessionsByNameKey.remove(nameKey, session);
			return false;
		}
		return session.address().equals(address);
	}

	public boolean revoke(String nameKey) {
		return sessionsByNameKey.remove(nameKey) != null;
	}
}
