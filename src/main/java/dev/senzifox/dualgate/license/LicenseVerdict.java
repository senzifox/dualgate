package dev.senzifox.dualgate.license;

import java.util.UUID;

public sealed interface LicenseVerdict {
	record Licensed(UUID id, String name) implements LicenseVerdict {
	}

	record Unlicensed() implements LicenseVerdict {
	}

	record Unavailable(String reason) implements LicenseVerdict {
	}
}
