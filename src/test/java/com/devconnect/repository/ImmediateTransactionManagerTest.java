package com.devconnect.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.exception.ValidationException;
import com.devconnect.repository.memory.ImmediateTransactionManager;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

class ImmediateTransactionManagerTest {

    private final ImmediateTransactionManager transactions = new ImmediateTransactionManager();

    @Test
    void supplierOverloadExecutesTheSuppliedWorkAndReturnsItsResult() {
        AtomicBoolean executed = new AtomicBoolean(false);

        String result = transactions.inTransaction(() -> {
            executed.set(true);
            return "saved";
        });

        assertTrue(executed.get());
        assertEquals("saved", result);
    }

    @Test
    void runnableOverloadExecutesTheSuppliedWork() {
        AtomicBoolean executed = new AtomicBoolean(false);

        transactions.inTransaction(() -> executed.set(true));

        assertTrue(executed.get());
    }

    @Test
    void supplierOverloadPropagatesWorkExceptions() {
        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> transactions.inTransaction((Supplier<String>) () -> {
                    throw new ValidationException("Work failed.");
                }));

        assertEquals("Work failed.", exception.getMessage());
    }

    @Test
    void runnableOverloadPropagatesWorkExceptions() {
        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> transactions.inTransaction((Runnable) () -> {
                    throw new ValidationException("Work failed.");
                }));

        assertEquals("Work failed.", exception.getMessage());
    }

    @Test
    void bothOverloadsRejectNullWork() {
        NullPointerException supplierFailure = assertThrows(
                NullPointerException.class,
                () -> transactions.inTransaction((Supplier<String>) null));
        NullPointerException runnableFailure = assertThrows(
                NullPointerException.class,
                () -> transactions.inTransaction((Runnable) null));

        assertEquals("Transaction work is required.", supplierFailure.getMessage());
        assertEquals("Transaction work is required.", runnableFailure.getMessage());
    }
}
