package com.devconnect.dto;

import java.util.Arrays;

/**
 * Registration input collected from the CLI.
 *
 * <p>This object owns a copy of the password characters. {@link #clearPassword()} must be called
 * after registration processing so the plain password is not retained.
 */
public final class RegistrationRequest {

    private final String fullName;
    private final String username;
    private final String email;
    private final char[] password;

    public RegistrationRequest(String fullName, String username, String email, char[] password) {
        this.fullName = fullName;
        this.username = username;
        this.email = email;
        this.password = password == null ? new char[0] : Arrays.copyOf(password, password.length);
    }

    public String fullName() {
        return fullName;
    }

    public String username() {
        return username;
    }

    public String email() {
        return email;
    }

    /**
     * Returns a copy of the password characters. The caller must clear the returned array.
     */
    public char[] password() {
        return Arrays.copyOf(password, password.length);
    }

    public void clearPassword() {
        Arrays.fill(password, '\0');
    }
}
