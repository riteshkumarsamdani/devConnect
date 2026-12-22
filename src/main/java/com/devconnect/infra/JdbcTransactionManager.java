package com.devconnect.infra;

import com.devconnect.exception.DataAccessException;
import com.devconnect.repository.TransactionManager;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Runs work atomically on the shared session connection.
 * Nested calls join the outer transaction. A nested failure marks that transaction rollback-only.
 */
public final class JdbcTransactionManager implements TransactionManager {

    private static final String WORK_REQUIRED = "Transaction work is required.";
    private static final String START_FAILED = "The transaction could not be started.";
    private static final String COMMIT_FAILED = "The transaction could not be committed.";
    private static final String ROLLBACK_ONLY =
            "The transaction was rolled back because an inner operation failed.";
    private static final String PARTICIPATING_ROLLBACK_ONLY =
            "The operation cannot be considered successful because an inner operation failed. "
                    + "The external transaction was left unchanged.";
    private static final String ROLLBACK_UNCONFIRMED =
            "The transaction rollback could not be confirmed. Auto-commit was left disabled.";
    private static final String CONNECTION_UNSAFE =
            "The database connection is unsafe after an unconfirmed rollback.";
    private static final String RESTORE_FAILED = "The connection auto-commit state could not be restored.";

    private final ConnectionProvider connectionProvider;
    private int nestingDepth;
    private boolean rollbackOnly;
    private boolean ownedTransactionSettled;
    private boolean connectionUnsafe;

    public JdbcTransactionManager(ConnectionProvider connectionProvider) {
        this.connectionProvider = Objects.requireNonNull(connectionProvider, "connectionProvider");
    }

    @Override
    public <T> T inTransaction(Supplier<T> work) {
        rejectUnsafeConnection();
        Supplier<T> requiredWork = Objects.requireNonNull(work, WORK_REQUIRED);
        if (nestingDepth > 0) {
            return joinActiveTransaction(requiredWork);
        }
        if (!autoCommitEnabled()) {
            return participateInOpenTransaction(requiredWork);
        }
        return beginOwnedTransaction(requiredWork);
    }

    @Override
    public void inTransaction(Runnable work) {
        Runnable requiredWork = Objects.requireNonNull(work, WORK_REQUIRED);
        inTransaction(() -> {
            requiredWork.run();
            return Boolean.TRUE;
        });
    }

    private <T> T joinActiveTransaction(Supplier<T> work) {
        nestingDepth++;
        try {
            return work.get();
        } catch (RuntimeException | Error failure) {
            rollbackOnly = true;
            throw failure;
        } finally {
            nestingDepth--;
        }
    }

    private <T> T participateInOpenTransaction(Supplier<T> work) {
        nestingDepth = 1;
        rollbackOnly = false;
        try {
            T result = work.get();
            rejectUnsuccessfulParticipation();
            return result;
        } finally {
            nestingDepth = 0;
            rollbackOnly = false;
        }
    }

    private void rejectUnsuccessfulParticipation() {
        if (rollbackOnly) {
            throw new DataAccessException(PARTICIPATING_ROLLBACK_ONLY);
        }
    }

    private <T> T beginOwnedTransaction(Supplier<T> work) {
        Connection connection = connection();
        disableAutoCommit(connection);
        nestingDepth = 1;
        rollbackOnly = false;
        ownedTransactionSettled = false;
        Throwable primaryFailure = null;
        try {
            return completeOwnedWork(connection, work);
        } catch (RuntimeException | Error failure) {
            primaryFailure = failure;
            throw failure;
        } finally {
            nestingDepth = 0;
            rollbackOnly = false;
            finishOwnedTransaction(connection, primaryFailure);
            ownedTransactionSettled = false;
        }
    }

    private <T> T completeOwnedWork(Connection connection, Supplier<T> work) {
        T result;
        try {
            result = work.get();
        } catch (RuntimeException | Error workFailure) {
            settleByRollback(connection, workFailure);
            throw workFailure;
        }
        if (rollbackOnly) {
            DataAccessException incomplete = new DataAccessException(ROLLBACK_ONLY);
            settleByRollback(connection, incomplete);
            throw incomplete;
        }
        commit(connection);
        return result;
    }

    private void commit(Connection connection) {
        try {
            connection.commit();
            ownedTransactionSettled = true;
        } catch (SQLException commitFailure) {
            DataAccessException wrapped = new DataAccessException(COMMIT_FAILED, commitFailure);
            settleByRollback(connection, wrapped);
            throw wrapped;
        }
    }

    private void settleByRollback(Connection connection, Throwable primaryFailure) {
        ownedTransactionSettled = rollback(connection, primaryFailure);
    }

    private boolean rollback(Connection connection, Throwable primaryFailure) {
        try {
            connection.rollback();
            return true;
        } catch (SQLException rollbackFailure) {
            connectionUnsafe = true;
            primaryFailure.addSuppressed(rollbackFailure);
            primaryFailure.addSuppressed(new DataAccessException(ROLLBACK_UNCONFIRMED));
            return false;
        }
    }

    private void rejectUnsafeConnection() {
        if (connectionUnsafe) {
            throw new DataAccessException(CONNECTION_UNSAFE);
        }
    }

    private void finishOwnedTransaction(Connection connection, Throwable primaryFailure) {
        if (!ownedTransactionSettled) {
            return;
        }
        restoreAutoCommit(connection, true, primaryFailure);
    }

    private boolean autoCommitEnabled() {
        try {
            return connection().getAutoCommit();
        } catch (SQLException exception) {
            throw new DataAccessException(START_FAILED, exception);
        }
    }

    private static void disableAutoCommit(Connection connection) {
        try {
            connection.setAutoCommit(false);
        } catch (SQLException exception) {
            throw new DataAccessException(START_FAILED, exception);
        }
    }

    private static void restoreAutoCommit(
            Connection connection, boolean originalAutoCommit, Throwable primaryFailure) {
        try {
            connection.setAutoCommit(originalAutoCommit);
        } catch (SQLException restoreFailure) {
            if (primaryFailure != null) {
                primaryFailure.addSuppressed(restoreFailure);
                return;
            }
            throw new DataAccessException(RESTORE_FAILED, restoreFailure);
        }
    }

    private Connection connection() {
        return connectionProvider.connection();
    }
}
