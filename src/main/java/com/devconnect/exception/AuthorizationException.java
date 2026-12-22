package com.devconnect.exception;

/**
 * Indicates that the current user is not allowed to perform an action.
 */
public class AuthorizationException extends DevConnectException {

    public AuthorizationException(String message) {
        super(message);
    }

    public AuthorizationException(String message, Throwable cause) {
        super(message, cause);
    }
}
