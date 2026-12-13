package dev.senzifox.dualgate.credential;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.senzifox.dualgate.config.DualgateConfig;
import dev.senzifox.dualgate.credential.PasswordRules.PasswordProblem;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PasswordRulesTest {
	private final DualgateConfig config = DualgateConfig.DEFAULTS;

	@Test
	void acceptsMatchingPasswordOfMinimumLength() {
		String password = "a".repeat(config.passwordMinLength());
		assertEquals(Optional.empty(), PasswordRules.check(password, password, config));
	}

	@Test
	void rejectsShortPassword() {
		String password = "a".repeat(config.passwordMinLength() - 1);
		assertEquals(Optional.of(PasswordProblem.TOO_SHORT), PasswordRules.check(password, password, config));
	}

	@Test
	void rejectsLongPassword() {
		String password = "a".repeat(DualgateConfig.PASSWORD_MAX_LENGTH + 1);
		assertEquals(Optional.of(PasswordProblem.TOO_LONG), PasswordRules.check(password, password, config));
	}

	@Test
	void rejectsMismatchedConfirmation() {
		assertEquals(Optional.of(PasswordProblem.MISMATCH), PasswordRules.check("password1", "password2", config));
	}
}
