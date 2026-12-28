package com.devconnect.repository.sqlite;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.exception.DataAccessException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.SqlExecutor;
import com.devconnect.repository.ContributorRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

public final class SqliteContributorRepository implements ContributorRepository {

    private static final String INSERT_IF_ABSENT = """
            INSERT INTO article_contributors (article_id, user_id, first_contributed_at)
            VALUES (?, ?, ?)
            ON CONFLICT(article_id, user_id) DO NOTHING
            """;
    private static final String FIND_BY_ARTICLE = """
            SELECT u.id, u.full_name, u.username, u.email, u.password_hash, u.role, u.is_active
            FROM article_contributors ac
            JOIN users u ON u.id = ac.user_id
            WHERE ac.article_id = ?
            ORDER BY ac.first_contributed_at, u.id
            """;
    private static final int ACTIVE_FLAG = 1;

    private final SqlExecutor sqlExecutor;
    private final Clock clock;

    public SqliteContributorRepository(ConnectionProvider connectionProvider, Clock clock) {
        this.sqlExecutor = new SqlExecutor(Objects.requireNonNull(connectionProvider, "connectionProvider"));
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public void addIfAbsent(int articleId, int userId) {
        sqlExecutor.update(
                INSERT_IF_ABSENT,
                "The article contributor could not be saved.",
                articleId,
                userId,
                storedTime(LocalDateTime.now(clock)));
    }

    @Override
    public List<User> findByArticle(int articleId) {
        return sqlExecutor.query(
                FIND_BY_ARTICLE, "Article contributors could not be loaded.", this::mapUser, articleId);
    }

    private User mapUser(ResultSet resultSet) throws SQLException {
        return new User(
                resultSet.getInt("id"),
                resultSet.getString("full_name"),
                resultSet.getString("username"),
                resultSet.getString("email"),
                resultSet.getString("password_hash"),
                roleFrom(resultSet.getString("role")),
                resultSet.getInt("is_active") == ACTIVE_FLAG);
    }

    private static String storedTime(LocalDateTime time) {
        return time.toString();
    }

    private static Role roleFrom(String storedRole) {
        try {
            return Role.valueOf(storedRole);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new DataAccessException("A stored user role is invalid.", exception);
        }
    }
}
