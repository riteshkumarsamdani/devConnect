package com.devconnect.repository.sqlite;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.domain.Verification;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.ValidationException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.SqlExecutor;
import com.devconnect.repository.VerificationRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Objects;
import java.util.Optional;

public final class SqliteVerificationRepository implements VerificationRepository {

    private static final String INSERT_VERIFICATION = """
            INSERT INTO verifications (article_id, status, reviewer_id, note, reviewed_at)
            VALUES (?, ?, ?, ?, ?)
            """;
    private static final String INSERT_VERIFICATION_WITH_ID = """
            INSERT INTO verifications (id, article_id, status, reviewer_id, note, reviewed_at)
            VALUES (?, ?, ?, ?, ?, ?)
            """;
    private static final String FIND_LATEST = """
            SELECT
              v.id,
              v.article_id,
              v.status,
              v.note,
              v.reviewed_at,
              u.id AS reviewer_id,
              u.full_name,
              u.username,
              u.email,
              u.password_hash,
              u.role,
              u.is_active
            FROM verifications v
            JOIN users u ON u.id = v.reviewer_id
            WHERE v.article_id = ?
            ORDER BY v.reviewed_at DESC, v.id DESC
            LIMIT 1
            """;
    private static final int ACTIVE_FLAG = 1;

    private final SqlExecutor sqlExecutor;

    public SqliteVerificationRepository(ConnectionProvider connectionProvider) {
        this.sqlExecutor = new SqlExecutor(Objects.requireNonNull(connectionProvider, "connectionProvider"));
    }

    @Override
    public Verification insert(Verification verification) {
        Verification incoming = requireVerification(verification);
        if (incoming.id() > 0) {
            insertWithAssignedId(incoming);
            return incoming;
        }
        int generatedId = sqlExecutor.insertReturningId(
                INSERT_VERIFICATION,
                "The verification could not be saved.",
                incoming.articleId(),
                incoming.status().name(),
                incoming.reviewer().id(),
                incoming.note(),
                storedTime(incoming.reviewedAt()));
        return copyWithId(incoming, generatedId);
    }

    @Override
    public Optional<Verification> findLatest(int articleId) {
        return sqlExecutor.queryOne(
                FIND_LATEST, "The verification could not be loaded.", this::mapVerification, articleId);
    }

    private void insertWithAssignedId(Verification verification) {
        sqlExecutor.update(
                INSERT_VERIFICATION_WITH_ID,
                "The verification could not be saved.",
                verification.id(),
                verification.articleId(),
                verification.status().name(),
                verification.reviewer().id(),
                verification.note(),
                storedTime(verification.reviewedAt()));
    }

    private Verification mapVerification(ResultSet resultSet) throws SQLException {
        return new Verification(
                resultSet.getInt("id"),
                resultSet.getInt("article_id"),
                statusFrom(resultSet.getString("status")),
                mapReviewer(resultSet),
                resultSet.getString("note"),
                timeFrom(resultSet.getString("reviewed_at")));
    }

    private User mapReviewer(ResultSet resultSet) throws SQLException {
        return new User(
                resultSet.getInt("reviewer_id"),
                resultSet.getString("full_name"),
                resultSet.getString("username"),
                resultSet.getString("email"),
                resultSet.getString("password_hash"),
                roleFrom(resultSet.getString("role")),
                resultSet.getInt("is_active") == ACTIVE_FLAG);
    }

    private static Verification copyWithId(Verification verification, int verificationId) {
        return new Verification(
                verificationId,
                verification.articleId(),
                verification.status(),
                verification.reviewer(),
                verification.note(),
                verification.reviewedAt());
    }

    private static Verification requireVerification(Verification verification) {
        if (verification == null) {
            throw new ValidationException("Verification is required.");
        }
        return verification;
    }

    private static String storedTime(LocalDateTime time) {
        return time.toString();
    }

    private static LocalDateTime timeFrom(String storedTime) {
        try {
            return LocalDateTime.parse(storedTime);
        } catch (DateTimeParseException | NullPointerException exception) {
            throw new DataAccessException("A stored verification timestamp is invalid.", exception);
        }
    }

    private static VerificationStatus statusFrom(String storedStatus) {
        try {
            return VerificationStatus.valueOf(storedStatus);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new DataAccessException("A stored verification status is invalid.", exception);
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
