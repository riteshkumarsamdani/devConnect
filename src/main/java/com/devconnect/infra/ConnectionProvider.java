package com.devconnect.infra;

import com.devconnect.exception.DataAccessException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Objects;

/**
 * Opens and reuses one SQLite connection for the console session.
 * Foreign-key enforcement is enabled on every newly opened connection.
 */
public final class ConnectionProvider implements AutoCloseable {

    public static final String DEFAULT_DATABASE_FILE = "devconnect.db";

    private static final String FOREIGN_KEYS_PRAGMA = "PRAGMA foreign_keys = ON";
    private static final String FOREIGN_KEYS_QUERY = "PRAGMA foreign_keys";
    private static final int FOREIGN_KEYS_ENABLED = 1;

    private final Path databasePath;
    private final ConnectionOpener connectionOpener;
    private Connection connection;

    public ConnectionProvider() {
        this(Path.of(DEFAULT_DATABASE_FILE));
    }

    public ConnectionProvider(Path databasePath) {
        this(databasePath, DriverManager::getConnection);
    }

    ConnectionProvider(Path databasePath, ConnectionOpener connectionOpener) {
        this.databasePath = Objects.requireNonNull(databasePath, "databasePath").toAbsolutePath().normalize();
        this.connectionOpener = Objects.requireNonNull(connectionOpener, "connectionOpener");
    }

    public synchronized Connection connection() {
        if (connection == null) {
            connection = openConnection();
        }
        return connection;
    }

    synchronized boolean hasOpenConnection() {
        try {
            return connection != null && !connection.isClosed();
        } catch (SQLException exception) {
            return false;
        }
    }

    @Override
    public synchronized void close() {
        if (connection == null) {
            return;
        }
        try {
            connection.close();
        } catch (SQLException exception) {
            throw new DataAccessException("The database connection could not be closed.", exception);
        } finally {
            connection = null;
        }
    }

    private Connection openConnection() {
        createParentDirectory();
        Connection opened = null;
        try {
            opened = connectionOpener.open(jdbcUrl());
            enableForeignKeys(opened);
            return opened;
        } catch (SQLException exception) {
            closeAfterFailure(opened, exception);
            throw new DataAccessException("The database could not be opened.", exception);
        } catch (DataAccessException exception) {
            closeAfterFailure(opened, exception);
            throw exception;
        }
    }

    private void createParentDirectory() {
        Path parentDirectory = databasePath.getParent();
        if (parentDirectory == null) {
            return;
        }
        try {
            Files.createDirectories(parentDirectory);
        } catch (IOException exception) {
            throw new DataAccessException("The database directory could not be created.", exception);
        }
    }

    private void enableForeignKeys(Connection opened) throws SQLException {
        try (Statement statement = opened.createStatement()) {
            statement.execute(FOREIGN_KEYS_PRAGMA);
        }
        if (!foreignKeysAreEnabled(opened)) {
            throw new DataAccessException("Foreign key enforcement could not be enabled.");
        }
    }

    private boolean foreignKeysAreEnabled(Connection opened) throws SQLException {
        try (Statement statement = opened.createStatement();
                ResultSet resultSet = statement.executeQuery(FOREIGN_KEYS_QUERY)) {
            return resultSet.next() && resultSet.getInt(1) == FOREIGN_KEYS_ENABLED;
        }
    }

    private String jdbcUrl() {
        return "jdbc:sqlite:" + databasePath;
    }

    private static void closeAfterFailure(Connection opened, Exception primaryFailure) {
        if (opened == null) {
            return;
        }
        try {
            opened.close();
        } catch (SQLException closeFailure) {
            primaryFailure.addSuppressed(closeFailure);
        }
    }

    @FunctionalInterface
    interface ConnectionOpener {
        Connection open(String jdbcUrl) throws SQLException;
    }
}
