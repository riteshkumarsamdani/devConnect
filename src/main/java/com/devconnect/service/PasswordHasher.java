package com.devconnect.service;

/**
 * Hashes passwords for storage and verifies a candidate password against a stored hash.
 * Implementations must never persist, print, or log the plain password.
 */
public interface PasswordHasher {

    /**
     * Returns an encoded hash of {@code password}. The caller retains ownership of the array.
     */
    String hash(char[] password);

    /**
     * Returns whether {@code password} matches {@code encodedHash}.
     * Malformed stored hashes fail closed and return {@code false}.
     * The caller retains ownership of the array.
     */
    boolean matches(char[] password, String encodedHash);
}
