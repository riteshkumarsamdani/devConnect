package com.devconnect.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

class ExceptionHierarchyTest {

    @Test
    void validationExceptionCarriesAMeaningfulMessage() {
        ValidationException exception = new ValidationException("Score must be between 1 and 5.");

        assertEquals("Score must be between 1 and 5.", exception.getMessage());
        assertInstanceOf(DevConnectException.class, exception);
        assertInstanceOf(RuntimeException.class, exception);
    }

    @Test
    void authorizationExceptionCarriesAMeaningfulMessage() {
        AuthorizationException exception = new AuthorizationException("Only a reviewer can verify an article.");

        assertEquals("Only a reviewer can verify an article.", exception.getMessage());
        assertInstanceOf(DevConnectException.class, exception);
    }

    @Test
    void notFoundExceptionCarriesAMeaningfulMessage() {
        NotFoundException exception = new NotFoundException("Article 42 was not found.");

        assertEquals("Article 42 was not found.", exception.getMessage());
        assertInstanceOf(DevConnectException.class, exception);
    }

    @Test
    void duplicateExceptionCarriesAMeaningfulMessage() {
        DuplicateException exception = new DuplicateException("Username alex is already taken.");

        assertEquals("Username alex is already taken.", exception.getMessage());
        assertInstanceOf(DevConnectException.class, exception);
    }

    @Test
    void authenticationExceptionCarriesAMeaningfulMessage() {
        AuthenticationException exception = new AuthenticationException("Invalid username or password");

        assertEquals("Invalid username or password", exception.getMessage());
        assertInstanceOf(DevConnectException.class, exception);
    }

    @Test
    void dataAccessExceptionPreservesTheOriginalCause() {
        IllegalStateException cause = new IllegalStateException("disk I/O error");

        DataAccessException exception = new DataAccessException("Could not save the article.", cause);

        assertEquals("Could not save the article.", exception.getMessage());
        assertSame(cause, exception.getCause());
        assertInstanceOf(DevConnectException.class, exception);
    }
}
