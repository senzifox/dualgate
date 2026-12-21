package dev.senzifox.dualgate.login;

import dev.senzifox.dualgate.PlayerNames;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.Connection;

public final class PendingLogins {
	private final Map<String, UnlicensedLogin> loginsByKey = new ConcurrentHashMap<>();

	public record Reservation(boolean isReserved, Optional<UnlicensedLogin> replaced) {
	}

	public Reservation reserve(UnlicensedLogin login) {
		List<UnlicensedLogin> replaced = new ArrayList<>(1);
		UnlicensedLogin holder = loginsByKey.compute(PlayerNames.key(login.name()), (ignored, existing) -> {
			if (existing == null || !existing.isConnected()) {
				return login;
			}
			if (existing.canBeReplacedBy(login)) {
				replaced.add(existing);
				return login;
			}
			return existing;
		});
		return new Reservation(holder == login, replaced.stream().findFirst());
	}

	public Optional<UnlicensedLogin> find(String name) {
		return Optional.ofNullable(loginsByKey.get(PlayerNames.key(name)));
	}

	public void release(UnlicensedLogin login) {
		loginsByKey.remove(PlayerNames.key(login.name()), login);
	}

	public void releaseOn(String name, Connection connection) {
		loginsByKey.computeIfPresent(PlayerNames.key(name), (ignored, existing) -> existing.isOn(connection) ? null : existing);
	}
}
