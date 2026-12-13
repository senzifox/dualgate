package dev.senzifox.dualgate.login;

import net.minecraft.network.chat.Component;

public sealed interface LoginRoute {
	record Licensed() implements LoginRoute {
	}

	record Unlicensed() implements LoginRoute {
	}

	record Rejected(Component reason) implements LoginRoute {
	}
}
