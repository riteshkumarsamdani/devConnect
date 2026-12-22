package com.devconnect.repository.memory;

import com.devconnect.repository.TransactionManager;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Runs the supplied work immediately. Used by unit tests that do not need JDBC commit or rollback.
 */
public final class ImmediateTransactionManager implements TransactionManager {

    private static final String WORK_REQUIRED = "Transaction work is required.";

    @Override
    public <T> T inTransaction(Supplier<T> work) {
        return Objects.requireNonNull(work, WORK_REQUIRED).get();
    }

    @Override
    public void inTransaction(Runnable work) {
        Objects.requireNonNull(work, WORK_REQUIRED).run();
    }
}
