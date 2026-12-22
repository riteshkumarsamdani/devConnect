package com.devconnect.exception;

/**
 * Root unchecked exception for DevConnect application failures.
 */
public abstract class DevConnectException extends RuntimeException {

    protected DevConnectException(String message) {
        super(requireMessage(message));
    }

    protected DevConnectException(String message, Throwable cause) {
        super(requireMessage(message), cause);
    }

    private static String requireMessage(String message) {
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("Exception message is required.");
        }
        return message;
    }
}
