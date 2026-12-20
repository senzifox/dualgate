package dev.senzifox.dualgate.config;

import java.util.Objects;

public record DualgateConfig(
	boolean allowUnlicensed,
	UnlicensedRegistration unlicensedRegistration,
	int loginTimeoutSeconds,
	int maxLoginAttempts,
	int lockoutSeconds,
	int maxFailuresPerAddress,
	int failureWindowSeconds,
	int passwordMinLength,
	int hashIterations,
	int licenseCacheTtlMinutes,
	boolean isIpSessionEnabled,
	int sessionTtlMinutes,
	String unlicensedPrefix,
	String language,
	String ledgerDatabasePath
) {
	public static final int PASSWORD_MAX_LENGTH = 64;
	public static final int UNLICENSED_PREFIX_MAX_LENGTH = 8;
	public static final DualgateConfig DEFAULTS = new DualgateConfig(
		true,
		UnlicensedRegistration.ALLOWLIST,
		60,
		3,
		300,
		10,
		600,
		6,
		600_000,
		60,
		true,
		120,
		"*",
		"ru",
		""
	);

	public DualgateConfig {
		Objects.requireNonNull(unlicensedRegistration, "unlicensedRegistration must be open or allowlist");
		Objects.requireNonNull(unlicensedPrefix, "unlicensedPrefix must be a string, empty for no marker");
		Objects.requireNonNull(language, "language must be a language code");
		Objects.requireNonNull(ledgerDatabasePath, "ledgerDatabasePath must be a path, empty to skip Ledger");
		requireRange("loginTimeoutSeconds", loginTimeoutSeconds, 10, 600);
		requireRange("maxLoginAttempts", maxLoginAttempts, 1, 20);
		requireRange("lockoutSeconds", lockoutSeconds, 0, 86_400);
		requireRange("maxFailuresPerAddress", maxFailuresPerAddress, 1, 10_000);
		requireRange("failureWindowSeconds", failureWindowSeconds, 10, 86_400);
		requireRange("passwordMinLength", passwordMinLength, 1, PASSWORD_MAX_LENGTH);
		requireRange("hashIterations", hashIterations, 10_000, 10_000_000);
		requireRange("licenseCacheTtlMinutes", licenseCacheTtlMinutes, 0, 10_080);
		requireRange("unlicensedPrefix length", unlicensedPrefix.length(), 0, UNLICENSED_PREFIX_MAX_LENGTH);
		requireRange("sessionTtlMinutes", sessionTtlMinutes, 1, 43_200);
	}

	private static void requireRange(String name, int value, int min, int max) {
		if (value < min || value > max) {
			throw new IllegalArgumentException(name + " must be between " + min + " and " + max + ", got " + value);
		}
	}
}
