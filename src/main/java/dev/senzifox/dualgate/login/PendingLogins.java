package dev.senzifox.dualgate.login;

import dev.senzifox.dualgate.PlayerNames;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public final class PendingLogins {
	private final Map<String, UnlicensedLogin> loginsByKey = new ConcurrentHashMap<>();

	public boolean reserve(UnlicensedLogin login) {
		String key = PlayerNames.key(login.name());
		loginsByKey.computeIfPresent(key, (ignored, existing) -> existing.isConnected() ? existing : null);
		return loginsByKey.putIfAbsent(key, login) == null;
	}

	public Optional<UnlicensedLogin> find(String name) {
		return Optional.ofNullable(loginsByKey.get(PlayerNames.key(name)));
	}

	public void release(UnlicensedLogin login) {
		loginsByKey.remove(PlayerNames.key(login.name()), login);
	}

	public void releaseJoinedPlayer(String name) {
		loginsByKey.remove(PlayerNames.key(name));
	}

	public void releaseIfDisconnected(String name) {
		loginsByKey.computeIfPresent(PlayerNames.key(name), (ignored, existing) -> existing.isConnected() ? existing : null);
	}
}
