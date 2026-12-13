package dev.senzifox.dualgate.credential;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public final class PasswordHasher {
	private static final String ALGORITHM = "PBKDF2WithHmacSHA256";
	private static final String SCHEME = "pbkdf2_sha256";
	private static final int SALT_BYTES = 16;
	private static final int KEY_BITS = 256;
	private static final SecureRandom RANDOM = new SecureRandom();

	private final int iterations;

	public PasswordHasher(int iterations) {
		this.iterations = iterations;
	}

	public String hash(String password) {
		byte[] salt = new byte[SALT_BYTES];
		RANDOM.nextBytes(salt);
		byte[] key = derive(password, salt, iterations);
		Base64.Encoder encoder = Base64.getEncoder().withoutPadding();
		return String.join("$", SCHEME, Integer.toString(iterations), encoder.encodeToString(salt), encoder.encodeToString(key));
	}

	public boolean matches(String password, String encodedHash) {
		String[] parts = encodedHash.split("\\$");
		if (parts.length != 4 || !parts[0].equals(SCHEME)) {
			return false;
		}
		try {
			int storedIterations = Integer.parseInt(parts[1]);
			Base64.Decoder decoder = Base64.getDecoder();
			byte[] salt = decoder.decode(parts[2]);
			byte[] expected = decoder.decode(parts[3]);
			return MessageDigest.isEqual(expected, derive(password, salt, storedIterations));
		} catch (IllegalArgumentException exception) {
			return false;
		}
	}

	private static byte[] derive(String password, byte[] salt, int iterations) {
		char[] characters = password.toCharArray();
		PBEKeySpec spec = new PBEKeySpec(characters, salt, iterations, KEY_BITS);
		try {
			return SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).getEncoded();
		} catch (GeneralSecurityException exception) {
			throw new IllegalStateException(ALGORITHM + " is unavailable", exception);
		} finally {
			spec.clearPassword();
			Arrays.fill(characters, '\0');
		}
	}
}
