package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class Pbkdf2PasswordHasherTest {

    private static final String PASSWORD = "correct-horse";
    private static final int SALT_LENGTH_BYTES = 16;
    private static final int HASH_LENGTH_BYTES = 32;
    private static final Duration REJECTION_TIMEOUT = Duration.ofSeconds(1);

    private Pbkdf2PasswordHasher hasher;

    @BeforeEach
    void setUp() {
        hasher = new Pbkdf2PasswordHasher();
    }

    @Test
    void hashDiffersFromTheOriginalPassword() {
        char[] password = PASSWORD.toCharArray();

        String encodedHash = hasher.hash(password);

        assertNotEquals(PASSWORD, encodedHash);
        assertFalse(encodedHash.contains(PASSWORD));
        assertTrue(encodedHash.contains(":"));
    }

    @Test
    void hashingTheSamePasswordTwiceProducesDifferentHashes() {
        char[] password = PASSWORD.toCharArray();

        String firstHash = hasher.hash(password);
        String secondHash = hasher.hash(password);

        assertNotEquals(firstHash, secondHash);
    }

    @Test
    void matchesReturnsTrueForTheCorrectPassword() {
        char[] password = PASSWORD.toCharArray();
        String encodedHash = hasher.hash(password);

        assertTrue(hasher.matches(PASSWORD.toCharArray(), encodedHash));
    }

    @Test
    void matchesReturnsFalseForAnIncorrectPassword() {
        String encodedHash = hasher.hash(PASSWORD.toCharArray());

        assertFalse(hasher.matches("wrong-password".toCharArray(), encodedHash));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"not-a-hash", "600000:only-two-parts", "abc:c2FsdA==:aGFzaA==", "0:c2FsdA==:aGFzaA==", "::::"})
    void matchesFailsSafelyForMalformedEncodedHashes(String encodedHash) {
        assertFalse(hasher.matches(PASSWORD.toCharArray(), encodedHash));
    }

    @Test
    void hashAndMatchesLeaveThePasswordInputUnchanged() {
        char[] password = PASSWORD.toCharArray();
        char[] originalPassword = Arrays.copyOf(password, password.length);

        String encodedHash = hasher.hash(password);
        hasher.matches(password, encodedHash);

        assertArrayEquals(originalPassword, password);
    }

    @Test
    void hashProducesTheProductionEncodedFormat() {
        String encodedHash = hasher.hash(PASSWORD.toCharArray());
        String[] parts = encodedHash.split(":", -1);

        assertEquals(3, parts.length);
        assertEquals(Integer.toString(Pbkdf2PasswordHasher.ITERATIONS), parts[0]);
        assertEquals(SALT_LENGTH_BYTES, Base64.getDecoder().decode(parts[1]).length);
        assertEquals(HASH_LENGTH_BYTES, Base64.getDecoder().decode(parts[2]).length);
    }

    @Test
    void matchesRejectsAnExcessiveIterationCountWithoutDerivingAKey() {
        String encodedHash = encodedHash(
                Integer.toString(Pbkdf2PasswordHasher.MAX_SUPPORTED_ITERATIONS + 1),
                filledBytes(SALT_LENGTH_BYTES),
                filledBytes(HASH_LENGTH_BYTES));

        assertTimeoutPreemptively(
                REJECTION_TIMEOUT, () -> assertFalse(hasher.matches(PASSWORD.toCharArray(), encodedHash)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "01", "+600000", "600000.0", "2147483648", "not-a-number"})
    void matchesRejectsUnsupportedOrMalformedIterationValues(String iterations) {
        String encodedHash = encodedHash(iterations, filledBytes(SALT_LENGTH_BYTES), filledBytes(HASH_LENGTH_BYTES));

        assertTimeoutPreemptively(
                REJECTION_TIMEOUT, () -> assertFalse(hasher.matches(PASSWORD.toCharArray(), encodedHash)));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 15, 17})
    void matchesRejectsASaltWithAnUnsupportedLength(int saltLength) {
        String encodedHash = encodedHash(
                Integer.toString(Pbkdf2PasswordHasher.ITERATIONS),
                filledBytes(saltLength),
                filledBytes(HASH_LENGTH_BYTES));

        assertFalse(hasher.matches(PASSWORD.toCharArray(), encodedHash));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 31, 33})
    void matchesRejectsAHashWithAnUnsupportedLength(int hashLength) {
        String encodedHash = encodedHash(
                Integer.toString(Pbkdf2PasswordHasher.ITERATIONS),
                filledBytes(SALT_LENGTH_BYTES),
                filledBytes(hashLength));

        assertFalse(hasher.matches(PASSWORD.toCharArray(), encodedHash));
    }

    @Test
    void matchesReturnsFalseForANullPasswordAndAValidEncodedHash() {
        String encodedHash = hasher.hash(PASSWORD.toCharArray());

        assertFalse(hasher.matches(null, encodedHash));
    }

    @Test
    void matchesRejectsMalformedBase64() {
        String encodedHash = Pbkdf2PasswordHasher.ITERATIONS + ":@@@:" + Base64.getEncoder()
                .encodeToString(filledBytes(HASH_LENGTH_BYTES));

        assertFalse(hasher.matches(PASSWORD.toCharArray(), encodedHash));
    }

    private static String encodedHash(String iterations, byte[] salt, byte[] hash) {
        Base64.Encoder encoder = Base64.getEncoder();
        return iterations + ":" + encoder.encodeToString(salt) + ":" + encoder.encodeToString(hash);
    }

    private static byte[] filledBytes(int length) {
        byte[] value = new byte[length];
        Arrays.fill(value, (byte) 7);
        return value;
    }
}
