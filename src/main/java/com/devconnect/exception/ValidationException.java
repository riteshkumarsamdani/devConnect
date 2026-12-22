package com.devconnect.exception;

/**
 * Indicates that input or domain data failed a validation rule.
 */
public class ValidationException extends DevConnectException {

    public ValidationException(String message) {
        super(message);
    }

    public ValidationException(String message, Throwable cause) {
        super(message, cause);
    }
}
