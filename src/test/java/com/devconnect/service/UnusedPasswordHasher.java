package com.devconnect.service;

/**
 * Test hasher for flows that construct collaborators without hashing passwords.
 */
public final class UnusedPasswordHasher implements PasswordHasher {

    @Override
    public String hash(char[] password) {
        return "unused-hash";
    }

    @Override
    public boolean matches(char[] password, String encodedHash) {
        return false;
    }
}
