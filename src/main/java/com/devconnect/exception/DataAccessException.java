package com.devconnect.exception;

/**
 * Indicates that a persistence operation failed.
 */
public class DataAccessException extends DevConnectException {

    public DataAccessException(String message) {
        super(message);
    }

    public DataAccessException(String message, Throwable cause) {
        super(message, cause);
    }
}
