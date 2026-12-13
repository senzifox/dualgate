package dev.senzifox.dualgate.credential;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PasswordHasherTest {
	private final PasswordHasher hasher = new PasswordHasher(10_000);

	@Test
	void matchesTheHashedPassword() {
		assertTrue(hasher.matches("correct horse", hasher.hash("correct horse")));
	}

	@Test
	void rejectsAnotherPassword() {
		assertFalse(hasher.matches("battery staple", hasher.hash("correct horse")));
	}

	@Test
	void saltsEveryHash() {
		assertNotEquals(hasher.hash("same"), hasher.hash("same"));
	}

	@Test
	void verifiesHashesMadeWithOtherIterations() {
		String hash = new PasswordHasher(20_000).hash("password");
		assertTrue(hasher.matches("password", hash));
	}

	@Test
	void rejectsMalformedHashes() {
		assertFalse(hasher.matches("password", "plain"));
		assertFalse(hasher.matches("password", "pbkdf2_sha256$x$y$z"));
		assertFalse(hasher.matches("password", "bcrypt$1$2$3"));
	}
}
