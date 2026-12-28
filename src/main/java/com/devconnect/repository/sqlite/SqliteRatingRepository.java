package com.devconnect.repository.sqlite;

import com.devconnect.domain.Rating;
import com.devconnect.dto.RatingSummary;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.ValidationException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.SqlExecutor;
import com.devconnect.repository.RatingRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;
import java.util.Optional;

public final class SqliteRatingRepository implements RatingRepository {

    private static final String UPSERT_RATING = """
            INSERT INTO ratings (article_id, user_id, score, updated_at)
            VALUES (?, ?, ?, ?)
            ON CONFLICT(article_id, user_id) DO UPDATE SET
              score = excluded.score,
              updated_at = excluded.updated_at
            """;
    private static final String FIND_RATING_ID =
            "SELECT id FROM ratings WHERE article_id = ? AND user_id = ?";
    private static final String SUMMARY_FOR_ARTICLE = """
            SELECT AVG(score) AS average_score, COUNT(*) AS rating_count
            FROM ratings
            WHERE article_id = ?
            """;

    private final SqlExecutor sqlExecutor;

    public SqliteRatingRepository(ConnectionProvider connectionProvider) {
        this(new SqlExecutor(Objects.requireNonNull(connectionProvider, "connectionProvider")));
    }

    public SqliteRatingRepository(SqlExecutor sqlExecutor) {
        this.sqlExecutor = Objects.requireNonNull(sqlExecutor, "sqlExecutor");
    }

    @Override
    public Rating saveOrUpdate(Rating rating) {
        if (rating == null) {
            throw new ValidationException("Rating is required.");
        }
        sqlExecutor.update(
                UPSERT_RATING,
                "The rating could not be saved.",
                rating.articleId(),
                rating.user().id(),
                rating.score(),
                SqliteRowMappers.storedTime(rating.updatedAt()));
        int persistedId = sqlExecutor
                .queryOne(
                        FIND_RATING_ID,
                        "The rating could not be loaded.",
                        resultSet -> resultSet.getInt("id"),
                        rating.articleId(),
                        rating.user().id())
                .orElseThrow(() -> new DataAccessException("The rating could not be loaded."));
        return new Rating(
                persistedId, rating.articleId(), rating.user(), rating.score(), rating.updatedAt());
    }

    @Override
    public RatingSummary summaryFor(int articleId) {
        return sqlExecutor
                .queryOne(
                        SUMMARY_FOR_ARTICLE,
                        "The rating summary could not be loaded.",
                        this::mapSummary,
                        articleId)
                .orElse(RatingSummary.none());
    }

    private RatingSummary mapSummary(ResultSet resultSet) throws SQLException {
        int ratingCount = resultSet.getInt("rating_count");
        if (ratingCount == 0) {
            return RatingSummary.none();
        }
        double rounded = SqliteRowMappers.roundedRating(resultSet.getDouble("average_score"));
        return new RatingSummary(Optional.of(rounded), ratingCount);
    }
}
