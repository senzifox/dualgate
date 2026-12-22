package dev.senzifox.dualgate.login;

import com.mojang.authlib.GameProfile;
import java.util.UUID;

public final class UnlicensedProfiles {
	private static final int NAME_BASED_UUID_VERSION = 3;

	private UnlicensedProfiles() {
	}

	public static boolean isUnlicensed(GameProfile profile) {
		return isUnlicensed(profile.id());
	}

	public static boolean isUnlicensed(UUID id) {
		return id.version() == NAME_BASED_UUID_VERSION;
	}
}
