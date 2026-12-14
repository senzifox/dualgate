package dev.senzifox.dualgate.marker;

import com.mojang.authlib.GameProfile;
import dev.senzifox.dualgate.Dualgate;
import dev.senzifox.dualgate.login.UnlicensedProfiles;
import java.util.Optional;
import net.minecraft.network.chat.Component;

public final class UnlicensedMarker {
	private UnlicensedMarker() {
	}

	public static boolean isMarked(GameProfile profile) {
		return prefix(profile).isPresent();
	}

	public static Component mark(GameProfile profile, Component name) {
		return prefix(profile).<Component>map(text -> Component.literal(text).append(name)).orElse(name);
	}

	private static Optional<String> prefix(GameProfile profile) {
		return Dualgate.runtime()
			.map(runtime -> runtime.config().unlicensedPrefix())
			.filter(text -> !text.isEmpty())
			.filter(text -> UnlicensedProfiles.isUnlicensed(profile));
	}
}
