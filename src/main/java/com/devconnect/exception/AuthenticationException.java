package com.devconnect.exception;

/**
 * Indicates that sign-in was refused because credentials were invalid or the account is deactivated.
 */
public class AuthenticationException extends DevConnectException {

    public AuthenticationException(String message) {
        super(message);
    }

    public AuthenticationException(String message, Throwable cause) {
        super(message, cause);
    }
}
