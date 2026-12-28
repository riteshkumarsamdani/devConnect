package com.devconnect.repository.sqlite;

import com.devconnect.domain.Encounter;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.ArticleSummary;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.ValidationException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.SqlExecutor;
import com.devconnect.repository.EncounterRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class SqliteEncounterRepository implements EncounterRepository {

    private static final String INSERT_ENCOUNTER_IF_ABSENT = """
            INSERT INTO encounters (article_id, user_id, encountered_on)
            VALUES (?, ?, ?)
            ON CONFLICT(article_id, user_id, encountered_on) DO NOTHING
            """;
    private static final String COUNT_FOR_ARTICLE =
            "SELECT COUNT(*) FROM encounters WHERE article_id = ?";
    private static final String FREQUENT_PROBLEMS_SELECT = """
            SELECT
              a.id,
              a.title,
              c.name AS technology,
              a.verification_status,
              (SELECT AVG(r.score) FROM ratings r WHERE r.article_id = a.id) AS average_rating,
              (SELECT COUNT(*) FROM ratings r WHERE r.article_id = a.id) AS rating_count,
              COUNT(e.id) AS encounter_count
            FROM articles a
            JOIN categories c ON c.id = a.category_id
            JOIN encounters e ON e.article_id = a.id
            """;
    private static final String FREQUENT_PROBLEMS_GROUP_ORDER = """
            GROUP BY a.id, a.title, c.name, a.verification_status
            HAVING COUNT(e.id) >= 1
            ORDER BY encounter_count DESC, a.title COLLATE NOCASE ASC, a.id ASC
            """;
    private static final String FREQUENT_PROBLEMS = FREQUENT_PROBLEMS_SELECT + FREQUENT_PROBLEMS_GROUP_ORDER;
    private static final String FREQUENT_PROBLEMS_IN_CATEGORY = FREQUENT_PROBLEMS_SELECT
            + "WHERE a.category_id = ?\n"
            + FREQUENT_PROBLEMS_GROUP_ORDER;

    private final SqlExecutor sqlExecutor;

    public SqliteEncounterRepository(ConnectionProvider connectionProvider) {
        this(new SqlExecutor(Objects.requireNonNull(connectionProvider, "connectionProvider")));
    }

    public SqliteEncounterRepository(SqlExecutor sqlExecutor) {
        this.sqlExecutor = Objects.requireNonNull(sqlExecutor, "sqlExecutor");
    }

    @Override
    public boolean addIfAbsent(Encounter encounter) {
        if (encounter == null) {
            throw new ValidationException("Encounter is required.");
        }
        int inserted = sqlExecutor.update(
                INSERT_ENCOUNTER_IF_ABSENT,
                "The encounter could not be saved.",
                encounter.articleId(),
                encounter.user().id(),
                encounter.encounteredOn().toString());
        return inserted == 1;
    }

    @Override
    public int countFor(int articleId) {
        return sqlExecutor
                .queryOne(
                        COUNT_FOR_ARTICLE,
                        "The encounter count could not be loaded.",
                        resultSet -> resultSet.getInt(1),
                        articleId)
                .orElse(0);
    }

    @Override
    public List<ArticleSummary> frequentProblems() {
        return sqlExecutor.query(FREQUENT_PROBLEMS, "Frequent problems could not be loaded.", this::mapSummary);
    }

    @Override
    public List<ArticleSummary> frequentProblemsInCategory(int categoryId) {
        return sqlExecutor.query(
                FREQUENT_PROBLEMS_IN_CATEGORY,
                "Frequent problems could not be loaded.",
                this::mapSummary,
                categoryId);
    }

    private ArticleSummary mapSummary(ResultSet resultSet) throws SQLException {
        int ratingCount = resultSet.getInt("rating_count");
        Optional<Double> averageRating =
                SqliteRowMappers.averageRating(ratingCount, resultSet.getDouble("average_rating"));
        return new ArticleSummary(
                resultSet.getInt("id"),
                resultSet.getString("title"),
                resultSet.getString("technology"),
                statusFrom(resultSet.getString("verification_status")),
                averageRating,
                ratingCount,
                resultSet.getInt("encounter_count"));
    }

    private static VerificationStatus statusFrom(String storedStatus) {
        try {
            return VerificationStatus.valueOf(storedStatus);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new DataAccessException("A stored article status is invalid.", exception);
        }
    }
}
