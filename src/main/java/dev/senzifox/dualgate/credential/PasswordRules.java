package dev.senzifox.dualgate.credential;

import dev.senzifox.dualgate.config.DualgateConfig;
import java.util.Optional;

public final class PasswordRules {
	private PasswordRules() {
	}

	public static Optional<PasswordProblem> check(String password, String confirmation, DualgateConfig config) {
		if (password.length() < config.passwordMinLength()) {
			return Optional.of(PasswordProblem.TOO_SHORT);
		}
		if (password.length() > DualgateConfig.PASSWORD_MAX_LENGTH) {
			return Optional.of(PasswordProblem.TOO_LONG);
		}
		if (!password.equals(confirmation)) {
			return Optional.of(PasswordProblem.MISMATCH);
		}
		return Optional.empty();
	}

	public enum PasswordProblem {
		TOO_SHORT,
		TOO_LONG,
		MISMATCH
	}
}
