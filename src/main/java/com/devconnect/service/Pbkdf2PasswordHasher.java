package com.devconnect.service;

import com.devconnect.exception.ValidationException;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * PBKDF2-HMAC-SHA256 password hasher.
 *
 * <p>Iteration count {@value #ITERATIONS} follows the OWASP Password Storage Cheat Sheet
 * recommendation for PBKDF2-HMAC-SHA256. {@link #MAX_SUPPORTED_ITERATIONS} is higher so older
 * hashes remain verifiable after a future cost increase, while a corrupted stored value cannot
 * force unbounded CPU work during verification. Each hash uses a fresh 16-byte salt and is stored
 * as {@code iterations:salt:hash} with Base64 salt and hash values.
 *
 * <p>Mutable temporary arrays are cleared on a best-effort basis. Java cannot guarantee complete
 * memory erasure of every password-derived value.
 */
public final class Pbkdf2PasswordHasher implements PasswordHasher {

    static final int ITERATIONS = 600_000;
    /**
     * Upper bound for stored iteration counts accepted by {@link #matches(char[], String)}.
     * Values above this limit are rejected without running PBKDF2.
     */
    static final int MAX_SUPPORTED_ITERATIONS = 10_000_000;
    private static final String ALGORITHM = "PBKDF2WithHmacSHA256";
    private static final int SALT_LENGTH_BYTES = 16;
    private static final int KEY_LENGTH_BITS = 256;
    private static final int KEY_LENGTH_BYTES = KEY_LENGTH_BITS / Byte.SIZE;
    private static final String SEPARATOR = ":";
    private static final int ENCODED_PART_COUNT = 3;
    private static final String ITERATION_TOKEN = "[1-9][0-9]*";

    private final SecureRandom secureRandom = new SecureRandom();

    @Override
    public String hash(char[] password) {
        char[] passwordCopy = null;
        byte[] salt = null;
        byte[] derivedKey = null;
        try {
            passwordCopy = copyPassword(password);
            salt = new byte[SALT_LENGTH_BYTES];
            secureRandom.nextBytes(salt);
            derivedKey = deriveKey(passwordCopy, salt, ITERATIONS);
            return encode(ITERATIONS, salt, derivedKey);
        } finally {
            clear(passwordCopy);
            clear(salt);
            clear(derivedKey);
        }
    }

    @Override
    public boolean matches(char[] password, String encodedHash) {
        if (password == null) {
            return false;
        }
        StoredHash storedHash = parse(encodedHash);
        if (storedHash == null) {
            return false;
        }
        char[] passwordCopy = Arrays.copyOf(password, password.length);
        byte[] candidateKey = null;
        try {
            candidateKey = deriveKey(passwordCopy, storedHash.salt(), storedHash.iterations());
            return MessageDigest.isEqual(candidateKey, storedHash.hash());
        } finally {
            clear(passwordCopy);
            storedHash.clear();
            clear(candidateKey);
        }
    }

    private static byte[] deriveKey(char[] password, byte[] salt, int iterations) {
        PBEKeySpec keySpec = new PBEKeySpec(password, salt, iterations, KEY_LENGTH_BITS);
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance(ALGORITHM);
            return factory.generateSecret(keySpec).getEncoded();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("PBKDF2 hashing is unavailable.", exception);
        } finally {
            keySpec.clearPassword();
        }
    }

    private static String encode(int iterations, byte[] salt, byte[] hash) {
        Base64.Encoder encoder = Base64.getEncoder();
        return iterations + SEPARATOR + encoder.encodeToString(salt) + SEPARATOR + encoder.encodeToString(hash);
    }

    private static StoredHash parse(String encodedHash) {
        if (encodedHash == null || encodedHash.isBlank()) {
            return null;
        }
        String[] parts = encodedHash.split(SEPARATOR, -1);
        if (parts.length != ENCODED_PART_COUNT) {
            return null;
        }
        byte[] salt = null;
        byte[] hash = null;
        try {
            Integer iterations = parseSupportedIterations(parts[0]);
            if (iterations == null) {
                return null;
            }
            salt = Base64.getDecoder().decode(parts[1]);
            hash = Base64.getDecoder().decode(parts[2]);
            if (salt.length != SALT_LENGTH_BYTES || hash.length != KEY_LENGTH_BYTES) {
                return null;
            }
            StoredHash storedHash = new StoredHash(iterations, salt, hash);
            salt = null;
            hash = null;
            return storedHash;
        } catch (IllegalArgumentException malformedEncoding) {
            return null;
        } finally {
            clear(salt);
            clear(hash);
        }
    }

    private static Integer parseSupportedIterations(String iterationToken) {
        if (iterationToken == null || !iterationToken.matches(ITERATION_TOKEN)) {
            return null;
        }
        try {
            int iterations = Integer.parseInt(iterationToken);
            if (iterations > MAX_SUPPORTED_ITERATIONS) {
                return null;
            }
            return iterations;
        } catch (NumberFormatException unsupportedIterationCount) {
            return null;
        }
    }

    private static char[] copyPassword(char[] password) {
        if (password == null) {
            throw new ValidationException("Password is required.");
        }
        return Arrays.copyOf(password, password.length);
    }

    private static void clear(char[] value) {
        if (value != null) {
            Arrays.fill(value, '\0');
        }
    }

    private static void clear(byte[] value) {
        if (value != null) {
            Arrays.fill(value, (byte) 0);
        }
    }

    private record StoredHash(int iterations, byte[] salt, byte[] hash) {

        private void clear() {
            Arrays.fill(salt, (byte) 0);
            Arrays.fill(hash, (byte) 0);
        }
    }
}
