package com.devconnect.infra;

import com.devconnect.exception.DataAccessException;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Runs parameterized SQLite statements on the shared session connection.
 * Statements and result sets are closed after each call; the connection stays open.
 */
public final class SqlExecutor {

    private static final int SQLITE_TRUE = 1;
    private static final int SQLITE_FALSE = 0;

    private final ConnectionProvider connectionProvider;

    public SqlExecutor(ConnectionProvider connectionProvider) {
        this.connectionProvider = Objects.requireNonNull(connectionProvider, "connectionProvider");
    }

    public <T> List<T> query(String sql, String failureMessage, RowMapper<T> rowMapper, Object... parameters) {
        Objects.requireNonNull(rowMapper, "rowMapper");
        try (PreparedStatement statement = prepare(sql, parameters);
                ResultSet resultSet = statement.executeQuery()) {
            return readAll(resultSet, rowMapper);
        } catch (SQLException exception) {
            throw wrap(failureMessage, exception);
        }
    }

    public <T> Optional<T> queryOne(
            String sql, String failureMessage, RowMapper<T> rowMapper, Object... parameters) {
        Objects.requireNonNull(rowMapper, "rowMapper");
        try (PreparedStatement statement = prepare(sql, parameters);
                ResultSet resultSet = statement.executeQuery()) {
            return readAtMostOne(resultSet, rowMapper, failureMessage);
        } catch (SQLException exception) {
            throw wrap(failureMessage, exception);
        }
    }

    public int update(String sql, String failureMessage, Object... parameters) {
        try (PreparedStatement statement = prepare(sql, parameters)) {
            return statement.executeUpdate();
        } catch (SQLException exception) {
            throw wrap(failureMessage, exception);
        }
    }

    public int insertReturningId(String sql, String failureMessage, Object... parameters) {
        try (PreparedStatement statement = prepareInsert(sql, parameters)) {
            statement.executeUpdate();
            return generatedId(statement, failureMessage);
        } catch (SQLException exception) {
            throw wrap(failureMessage, exception);
        }
    }

    private PreparedStatement prepare(String sql, Object[] parameters) throws SQLException {
        PreparedStatement statement = connectionProvider.connection().prepareStatement(requireSql(sql));
        try {
            bindParameters(statement, parameters);
            return statement;
        } catch (SQLException exception) {
            closeAfterFailure(statement, exception);
            throw exception;
        }
    }

    private PreparedStatement prepareInsert(String sql, Object[] parameters) throws SQLException {
        PreparedStatement statement = connectionProvider
                .connection()
                .prepareStatement(requireSql(sql), Statement.RETURN_GENERATED_KEYS);
        try {
            bindParameters(statement, parameters);
            return statement;
        } catch (SQLException exception) {
            closeAfterFailure(statement, exception);
            throw exception;
        }
    }

    private static <T> Optional<T> readAtMostOne(
            ResultSet resultSet, RowMapper<T> rowMapper, String failureMessage) throws SQLException {
        if (!resultSet.next()) {
            return Optional.empty();
        }
        T row = rowMapper.map(resultSet);
        if (resultSet.next()) {
            throw new DataAccessException(requireMessage(failureMessage));
        }
        return Optional.of(row);
    }

    private static <T> List<T> readAll(ResultSet resultSet, RowMapper<T> rowMapper) throws SQLException {
        List<T> rows = new ArrayList<>();
        while (resultSet.next()) {
            rows.add(rowMapper.map(resultSet));
        }
        return List.copyOf(rows);
    }

    private static int generatedId(PreparedStatement statement, String failureMessage) throws SQLException {
        try (ResultSet generatedKeys = statement.getGeneratedKeys()) {
            if (!generatedKeys.next()) {
                throw new DataAccessException(requireMessage(failureMessage));
            }
            return generatedKeys.getInt(1);
        }
    }

    private static void bindParameters(PreparedStatement statement, Object[] parameters) throws SQLException {
        Object[] values = parameters == null ? new Object[0] : parameters;
        for (int index = 0; index < values.length; index++) {
            bindValue(statement, index + 1, values[index]);
        }
    }

    private static void bindValue(PreparedStatement statement, int parameterIndex, Object value) throws SQLException {
        if (value instanceof Boolean flag) {
            statement.setInt(parameterIndex, flag ? SQLITE_TRUE : SQLITE_FALSE);
            return;
        }
        statement.setObject(parameterIndex, value);
    }

    private static void closeAfterFailure(PreparedStatement statement, SQLException primaryFailure) {
        try {
            statement.close();
        } catch (SQLException closeFailure) {
            primaryFailure.addSuppressed(closeFailure);
        }
    }

    private static DataAccessException wrap(String failureMessage, SQLException cause) {
        return new DataAccessException(requireMessage(failureMessage), cause);
    }

    private static String requireSql(String sql) {
        if (sql == null || sql.isBlank()) {
            throw new DataAccessException("A database statement is required.");
        }
        return sql;
    }

    private static String requireMessage(String failureMessage) {
        if (failureMessage == null || failureMessage.isBlank()) {
            throw new DataAccessException("A database failure message is required.");
        }
        return failureMessage;
    }

    @FunctionalInterface
    public interface RowMapper<T> {
        T map(ResultSet resultSet) throws SQLException;
    }
}
