package com.devconnect.service;

import java.util.Arrays;

/**
 * Deterministic test hasher that encodes a password from its hash code and length.
 */
public final class MappingPasswordHasher implements PasswordHasher {

    @Override
    public String hash(char[] password) {
        return "encoded-" + Integer.toHexString(Arrays.hashCode(password)) + "-" + password.length;
    }

    @Override
    public boolean matches(char[] password, String encodedHash) {
        return password != null && hash(password).equals(encodedHash);
    }
}
