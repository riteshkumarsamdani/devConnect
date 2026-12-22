package com.devconnect.exception;

/**
 * Indicates that a unique value is already in use.
 */
public class DuplicateException extends DevConnectException {

    public DuplicateException(String message) {
        super(message);
    }

    public DuplicateException(String message, Throwable cause) {
        super(message, cause);
    }
}
