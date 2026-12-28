package com.devconnect.exception;

/**
 * Signals that console input has ended and the current read cannot continue.
 */
public class EndOfInputException extends DevConnectException {

    public EndOfInputException(String message) {
        super(message);
    }

    public EndOfInputException(String message, Throwable cause) {
        super(message, cause);
    }
}
