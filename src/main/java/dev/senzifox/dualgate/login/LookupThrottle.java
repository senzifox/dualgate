package dev.senzifox.dualgate.login;

import java.net.InetAddress;
import java.util.HashMap;
import java.util.Map;

public final class LookupThrottle {
	private static final int MAX_LOOKUPS_PER_WINDOW = 10;
	private static final long WINDOW_MILLIS = 60_000;
	private static final int CLEANUP_THRESHOLD = 256;

	private final Map<InetAddress, Window> windowsByAddress = new HashMap<>();

	public synchronized boolean tryAcquire(InetAddress address) {
		long now = System.currentTimeMillis();
		if (windowsByAddress.size() > CLEANUP_THRESHOLD) {
			windowsByAddress.values().removeIf(window -> window.isExpired(now));
		}
		Window window = windowsByAddress.get(address);
		if (window == null || window.isExpired(now)) {
			windowsByAddress.put(address, new Window(now, 1));
			return true;
		}
		if (window.count() >= MAX_LOOKUPS_PER_WINDOW) {
			return false;
		}
		windowsByAddress.put(address, new Window(window.startMillis(), window.count() + 1));
		return true;
	}

	private record Window(long startMillis, int count) {
		boolean isExpired(long now) {
			return now - startMillis >= WINDOW_MILLIS;
		}
	}
}
