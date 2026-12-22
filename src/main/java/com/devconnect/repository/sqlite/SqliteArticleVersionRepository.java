package com.devconnect.repository.sqlite;

import com.devconnect.domain.ArticleVersion;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.ValidationException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.SqlExecutor;
import com.devconnect.repository.ArticleVersionRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class SqliteArticleVersionRepository implements ArticleVersionRepository {

    private static final String INSERT_VERSION = """
            INSERT INTO article_versions (
              article_id, version_number, snapshot, change_note, editor_id, saved_at)
            VALUES (?, ?, ?, ?, ?, ?)
            """;
    private static final String INSERT_VERSION_WITH_ID = """
            INSERT INTO article_versions (
              id, article_id, version_number, snapshot, change_note, editor_id, saved_at)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """;
    private static final String FIND_BY_ARTICLE = """
            SELECT
              v.id,
              v.article_id,
              v.version_number,
              v.snapshot,
              v.change_note,
              v.saved_at,
              u.id AS editor_id,
              u.full_name,
              u.username,
              u.email,
              u.password_hash,
              u.role,
              u.is_active
            FROM article_versions v
            JOIN users u ON u.id = v.editor_id
            WHERE v.article_id = ?
            ORDER BY v.version_number
            """;
    private static final String FIND_BY_ARTICLE_AND_VERSION = """
            SELECT
              v.id,
              v.article_id,
              v.version_number,
              v.snapshot,
              v.change_note,
              v.saved_at,
              u.id AS editor_id,
              u.full_name,
              u.username,
              u.email,
              u.password_hash,
              u.role,
              u.is_active
            FROM article_versions v
            JOIN users u ON u.id = v.editor_id
            WHERE v.article_id = ? AND v.version_number = ?
            ORDER BY v.version_number
            """;
    private static final int ACTIVE_FLAG = 1;

    private final SqlExecutor sqlExecutor;

    public SqliteArticleVersionRepository(ConnectionProvider connectionProvider) {
        this.sqlExecutor = new SqlExecutor(Objects.requireNonNull(connectionProvider, "connectionProvider"));
    }

    @Override
    public ArticleVersion insert(ArticleVersion version) {
        ArticleVersion incoming = requireVersion(version);
        if (incoming.id() > 0) {
            insertWithAssignedId(incoming);
            return incoming;
        }
        int generatedId = sqlExecutor.insertReturningId(
                INSERT_VERSION,
                "The article version could not be saved.",
                incoming.articleId(),
                incoming.versionNumber(),
                incoming.snapshot(),
                incoming.changeNote(),
                incoming.editor().id(),
                storedTime(incoming.savedAt()));
        return copyWithId(incoming, generatedId);
    }

    @Override
    public List<ArticleVersion> findByArticle(int articleId) {
        return sqlExecutor.query(
                FIND_BY_ARTICLE, "Article versions could not be loaded.", this::mapVersion, articleId);
    }

    @Override
    public Optional<ArticleVersion> find(int articleId, int versionNumber) {
        return sqlExecutor.queryOne(
                FIND_BY_ARTICLE_AND_VERSION,
                "The article version could not be loaded.",
                this::mapVersion,
                articleId,
                versionNumber);
    }

    private void insertWithAssignedId(ArticleVersion version) {
        sqlExecutor.update(
                INSERT_VERSION_WITH_ID,
                "The article version could not be saved.",
                version.id(),
                version.articleId(),
                version.versionNumber(),
                version.snapshot(),
                version.changeNote(),
                version.editor().id(),
                storedTime(version.savedAt()));
    }

    private ArticleVersion mapVersion(ResultSet resultSet) throws SQLException {
        return new ArticleVersion(
                resultSet.getInt("id"),
                resultSet.getInt("article_id"),
                resultSet.getInt("version_number"),
                resultSet.getString("snapshot"),
                resultSet.getString("change_note"),
                mapEditor(resultSet),
                timeFrom(resultSet.getString("saved_at")));
    }

    private User mapEditor(ResultSet resultSet) throws SQLException {
        return new User(
                resultSet.getInt("editor_id"),
                resultSet.getString("full_name"),
                resultSet.getString("username"),
                resultSet.getString("email"),
                resultSet.getString("password_hash"),
                roleFrom(resultSet.getString("role")),
                resultSet.getInt("is_active") == ACTIVE_FLAG);
    }

    private static ArticleVersion copyWithId(ArticleVersion version, int versionId) {
        return new ArticleVersion(
                versionId,
                version.articleId(),
                version.versionNumber(),
                version.snapshot(),
                version.changeNote(),
                version.editor(),
                version.savedAt());
    }

    private static ArticleVersion requireVersion(ArticleVersion version) {
        if (version == null) {
            throw new ValidationException("Article version is required.");
        }
        return version;
    }

    private static String storedTime(LocalDateTime time) {
        return time.toString();
    }

    private static LocalDateTime timeFrom(String storedTime) {
        try {
            return LocalDateTime.parse(storedTime);
        } catch (DateTimeParseException | NullPointerException exception) {
            throw new DataAccessException("A stored article version timestamp is invalid.", exception);
        }
    }

    private static Role roleFrom(String storedRole) {
        try {
            return Role.valueOf(storedRole);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new DataAccessException("A stored user role is invalid.", exception);
        }
    }
}
