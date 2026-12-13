package dev.senzifox.dualgate.storage;

import java.time.Instant;
import java.util.UUID;

public record UnlicensedAccount(String name, UUID id, String passwordHash, Instant registeredAt, Instant lastLoginAt, String lastAddress) {
	public UnlicensedAccount withLogin(Instant at, String address) {
		return new UnlicensedAccount(name, id, passwordHash, registeredAt, at, address);
	}

	public UnlicensedAccount withPasswordHash(String newPasswordHash) {
		return new UnlicensedAccount(name, id, newPasswordHash, registeredAt, lastLoginAt, lastAddress);
	}
}
