package dev.senzifox.dualgate;

import java.util.Locale;
import java.util.regex.Pattern;

public final class PlayerNames {
	private static final Pattern ACCOUNT_NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");

	private PlayerNames() {
	}

	public static boolean isAccountName(String name) {
		return ACCOUNT_NAME.matcher(name).matches();
	}

	public static String key(String name) {
		return name.toLowerCase(Locale.ROOT);
	}
}
