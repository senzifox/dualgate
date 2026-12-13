package dev.senzifox.dualgate.login;

import com.mojang.authlib.GameProfile;

public final class UnlicensedProfiles {
	private static final int NAME_BASED_UUID_VERSION = 3;

	private UnlicensedProfiles() {
	}

	public static boolean isUnlicensed(GameProfile profile) {
		return profile.id().version() == NAME_BASED_UUID_VERSION;
	}
}
