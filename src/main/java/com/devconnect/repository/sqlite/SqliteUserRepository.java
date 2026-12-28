package com.devconnect.repository.sqlite;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.SqlExecutor;
import com.devconnect.repository.UserRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class SqliteUserRepository implements UserRepository {

    private static final String INSERT_USER = """
            INSERT INTO users (full_name, username, email, password_hash, role, is_active)
            VALUES (?, ?, ?, ?, ?, ?)
            """;
    private static final String INSERT_USER_WITH_ID = """
            INSERT INTO users (id, full_name, username, email, password_hash, role, is_active)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """;
    private static final String FIND_BY_ID = """
            SELECT id, full_name, username, email, password_hash, role, is_active
            FROM users WHERE id = ?
            """;
    private static final String FIND_DISPLAY_BY_ID = """
            SELECT id, full_name, username, email, role, is_active
            FROM users WHERE id = ?
            """;
    private static final String FIND_BY_USERNAME = """
            SELECT id, full_name, username, email, password_hash, role, is_active
            FROM users WHERE username = ?
            """;
    private static final String EXISTS_BY_ID = "SELECT 1 FROM users WHERE id = ?";
    private static final String EXISTS_BY_USERNAME = "SELECT 1 FROM users WHERE username = ?";
    private static final String EXISTS_BY_EMAIL = "SELECT 1 FROM users WHERE email = ?";
    private static final String FIND_ALL = """
            SELECT id, full_name, username, email, password_hash, role, is_active
            FROM users ORDER BY id
            """;
    private static final String FIND_ALL_FOR_DISPLAY = """
            SELECT id, full_name, username, email, role, is_active
            FROM users ORDER BY id
            """;
    private static final String UPDATE_ROLE = "UPDATE users SET role = ? WHERE id = ?";
    private static final String UPDATE_ACTIVE = "UPDATE users SET is_active = ? WHERE id = ?";
    private static final String UPDATE_PASSWORD_HASH = "UPDATE users SET password_hash = ? WHERE id = ?";
    private static final String COUNT_ACTIVE_ADMINS =
            "SELECT COUNT(*) FROM users WHERE role = ? AND is_active = ?";
    private static final int ACTIVE_FLAG = 1;

    private final SqlExecutor sqlExecutor;

    public SqliteUserRepository(ConnectionProvider connectionProvider) {
        this(new SqlExecutor(Objects.requireNonNull(connectionProvider, "connectionProvider")));
    }

    public SqliteUserRepository(SqlExecutor sqlExecutor) {
        this.sqlExecutor = Objects.requireNonNull(sqlExecutor, "sqlExecutor");
    }

    @Override
    public User save(User user) {
        User incoming = requireUser(user);
        if (incoming.id() > 0) {
            insertWithAssignedId(incoming);
            return incoming;
        }
        int generatedId = sqlExecutor.insertReturningId(
                INSERT_USER,
                "The user could not be saved.",
                incoming.fullName(),
                incoming.username(),
                incoming.email(),
                incoming.passwordHash(),
                incoming.role().name(),
                incoming.active());
        return copyWithId(incoming, generatedId);
    }

    @Override
    public Optional<User> findById(int userId) {
        return sqlExecutor.queryOne(FIND_BY_ID, "The user could not be loaded.", this::mapUser, userId);
    }

    @Override
    public Optional<User> findDisplayById(int userId) {
        return sqlExecutor.queryOne(
                FIND_DISPLAY_BY_ID, "The user could not be loaded.", SqliteRowMappers::displayUser, userId);
    }

    @Override
    public Optional<User> findByUsername(String username) {
        return sqlExecutor.queryOne(
                FIND_BY_USERNAME, "The user could not be loaded.", this::mapUser, lookupValue(username));
    }

    @Override
    public boolean existsByUsername(String username) {
        return exists(EXISTS_BY_USERNAME, "Username existence could not be checked.", lookupValue(username));
    }

    @Override
    public boolean existsByEmail(String email) {
        return exists(EXISTS_BY_EMAIL, "Email existence could not be checked.", lookupValue(email));
    }

    @Override
    public List<User> findAll() {
        return sqlExecutor.query(FIND_ALL, "Users could not be loaded.", this::mapUser);
    }

    @Override
    public List<User> findAllForDisplay() {
        return sqlExecutor.query(
                FIND_ALL_FOR_DISPLAY, "Users could not be loaded.", SqliteRowMappers::displayUser);
    }

    @Override
    public void updateRole(int userId, Role role) {
        int updatedRows = sqlExecutor.update(
                UPDATE_ROLE, "The user role could not be updated.", requireRole(role).name(), userId);
        requireUpdatedOrExisting(userId, updatedRows, "The user role could not be updated.");
    }

    @Override
    public void updateActive(int userId, boolean active) {
        int updatedRows = sqlExecutor.update(
                UPDATE_ACTIVE, "The user status could not be updated.", active, userId);
        requireUpdatedOrExisting(userId, updatedRows, "The user status could not be updated.");
    }

    @Override
    public void updatePasswordHash(int userId, String passwordHash) {
        int updatedRows = sqlExecutor.update(
                UPDATE_PASSWORD_HASH,
                "The user password could not be updated.",
                requirePasswordHash(passwordHash),
                userId);
        requireUpdatedOrExisting(userId, updatedRows, "The user password could not be updated.");
    }

    @Override
    public int countActiveAdmins() {
        return sqlExecutor
                .queryOne(
                        COUNT_ACTIVE_ADMINS,
                        "Active administrators could not be counted.",
                        resultSet -> resultSet.getInt(1),
                        Role.ADMIN.name(),
                        ACTIVE_FLAG)
                .orElse(0);
    }

    private void insertWithAssignedId(User user) {
        sqlExecutor.update(
                INSERT_USER_WITH_ID,
                "The user could not be saved.",
                user.id(),
                user.fullName(),
                user.username(),
                user.email(),
                user.passwordHash(),
                user.role().name(),
                user.active());
    }

    private boolean exists(String sql, String failureMessage, String lookupValue) {
        return sqlExecutor.queryOne(sql, failureMessage, resultSet -> Boolean.TRUE, lookupValue).isPresent();
    }

    private boolean existsById(int userId) {
        return sqlExecutor
                .queryOne(EXISTS_BY_ID, "The user could not be loaded.", resultSet -> Boolean.TRUE, userId)
                .isPresent();
    }

    private void requireUpdatedOrExisting(int userId, int updatedRows, String failureMessage) {
        if (updatedRows == 1) {
            return;
        }
        if (updatedRows == 0) {
            requireExistingUser(userId);
            return;
        }
        throw new DataAccessException(failureMessage);
    }

    private void requireExistingUser(int userId) {
        if (!existsById(userId)) {
            throw new NotFoundException("User " + userId + " was not found.");
        }
    }

    private User mapUser(ResultSet resultSet) throws SQLException {
        return new User(
                resultSet.getInt("id"),
                resultSet.getString("full_name"),
                resultSet.getString("username"),
                resultSet.getString("email"),
                resultSet.getString("password_hash"),
                SqliteRowMappers.roleFrom(resultSet.getString("role")),
                resultSet.getInt("is_active") == ACTIVE_FLAG);
    }

    private static User copyWithId(User user, int userId) {
        return new User(
                userId,
                user.fullName(),
                user.username(),
                user.email(),
                user.passwordHash(),
                user.role(),
                user.active());
    }

    private static User requireUser(User user) {
        if (user == null) {
            throw new ValidationException("User is required.");
        }
        return user;
    }

    private static Role requireRole(Role role) {
        if (role == null) {
            throw new ValidationException("Role is required.");
        }
        return role;
    }

    private static String requirePasswordHash(String passwordHash) {
        if (passwordHash == null || passwordHash.isBlank()) {
            throw new ValidationException("Password hash is required.");
        }
        return passwordHash;
    }

    private static String lookupValue(String value) {
        if (value == null || value.isBlank()) {
            throw new ValidationException("Lookup value is required.");
        }
        return value.trim();
    }
}
