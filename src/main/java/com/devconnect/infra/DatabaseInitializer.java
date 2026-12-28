package com.devconnect.infra;

import com.devconnect.exception.DataAccessException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Creates the schema and seed categories without replacing existing application data.
 */
public final class DatabaseInitializer {

    private static final String SCHEMA_RESOURCE = "/schema.sql";
    private static final String INSERT_CATEGORY = "INSERT OR IGNORE INTO categories (name) VALUES (?)";
    private static final List<String> SEED_CATEGORIES = List.of(
            "Java",
            "C++",
            "SQL",
            "Embedded",
            "Git",
            "Build & Tooling",
            "Networking",
            "Other");

    private final ConnectionProvider connectionProvider;

    public DatabaseInitializer(ConnectionProvider connectionProvider) {
        this.connectionProvider = Objects.requireNonNull(connectionProvider, "connectionProvider");
    }

    public void initialize() {
        Connection connection = connectionProvider.connection();
        List<String> schemaStatements = schemaStatements();
        try {
            initializeAtomically(connection, schemaStatements);
        } catch (SQLException exception) {
            throw new DataAccessException("The database could not be initialized.", exception);
        }
    }

    private void initializeAtomically(Connection connection, List<String> schemaStatements) throws SQLException {
        boolean previousAutoCommit = connection.getAutoCommit();
        if (!previousAutoCommit) {
            applySchemaAndSeed(connection, schemaStatements);
            return;
        }
        connection.setAutoCommit(false);
        Exception primaryFailure = null;
        try {
            applySchemaAndSeed(connection, schemaStatements);
            connection.commit();
        } catch (SQLException | RuntimeException failure) {
            primaryFailure = failure;
            rollbackAfterFailure(connection, failure);
        } finally {
            restoreAutoCommit(connection, previousAutoCommit, primaryFailure);
        }
        rethrow(primaryFailure);
    }

    private void applySchemaAndSeed(Connection connection, List<String> schemaStatements) throws SQLException {
        executeSchema(connection, schemaStatements);
        seedCategories(connection);
    }

    private void executeSchema(Connection connection, List<String> schemaStatements) throws SQLException {
        for (String statementSql : schemaStatements) {
            try (Statement statement = connection.createStatement()) {
                statement.execute(statementSql);
            }
        }
    }

    private void seedCategories(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(INSERT_CATEGORY)) {
            for (String categoryName : SEED_CATEGORIES) {
                statement.setString(1, categoryName);
                statement.executeUpdate();
            }
        }
    }

    private List<String> schemaStatements() {
        return Arrays.stream(loadSchema().split(";"))
                .map(String::trim)
                .filter(statement -> !statement.isEmpty())
                .toList();
    }

    private String loadSchema() {
        try (InputStream schemaStream = DatabaseInitializer.class.getResourceAsStream(SCHEMA_RESOURCE)) {
            if (schemaStream == null) {
                throw new DataAccessException("The database schema could not be loaded.");
            }
            return new String(schemaStream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new DataAccessException("The database schema could not be loaded.", exception);
        }
    }

    private static void rollbackAfterFailure(Connection connection, Exception primaryFailure) {
        try {
            connection.rollback();
        } catch (SQLException rollbackFailure) {
            primaryFailure.addSuppressed(rollbackFailure);
        }
    }

    private static void restoreAutoCommit(
            Connection connection, boolean previousAutoCommit, Exception primaryFailure) throws SQLException {
        try {
            connection.setAutoCommit(previousAutoCommit);
        } catch (SQLException restoreFailure) {
            if (primaryFailure != null) {
                primaryFailure.addSuppressed(restoreFailure);
                return;
            }
            throw restoreFailure;
        }
    }

    private static void rethrow(Exception primaryFailure) throws SQLException {
        if (primaryFailure == null) {
            return;
        }
        if (primaryFailure instanceof SQLException sqlException) {
            throw sqlException;
        }
        throw (RuntimeException) primaryFailure;
    }
}
