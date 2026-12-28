package com.devconnect.exception;

/**
 * Indicates that a requested record does not exist.
 */
public class NotFoundException extends DevConnectException {

    public NotFoundException(String message) {
        super(message);
    }

    public NotFoundException(String message, Throwable cause) {
        super(message, cause);
    }
}
