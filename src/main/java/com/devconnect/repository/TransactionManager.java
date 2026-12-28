package com.devconnect.repository;

import java.util.function.Supplier;

/**
 * Runs work as one unit. JDBC implementations commit or roll back; test implementations may run work immediately.
 */
public interface TransactionManager {

    <T> T inTransaction(Supplier<T> work);

    void inTransaction(Runnable work);
}
