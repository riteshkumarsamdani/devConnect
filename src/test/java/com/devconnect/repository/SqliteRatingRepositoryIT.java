package com.devconnect.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Category;
import com.devconnect.domain.Rating;
import com.devconnect.domain.User;
import com.devconnect.dto.RatingSummary;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.DatabaseInitializer;
import com.devconnect.repository.sqlite.SqliteArticleRepository;
import com.devconnect.repository.sqlite.SqliteCategoryRepository;
import com.devconnect.repository.sqlite.SqliteRatingRepository;
import com.devconnect.repository.sqlite.SqliteUserRepository;
import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SqliteRatingRepositoryIT {

    private static final LocalDateTime UPDATED_AT = LocalDateTime.of(2026, 12, 21, 11, 0);
    private static final LocalDateTime LATER_UPDATED_AT = LocalDateTime.of(2026, 12, 21, 12, 30);

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private SqliteRatingRepository ratings;
    private User alice;
    private User bob;
    private User cara;
    private int articleId;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("rating-repository-it.db"));
        new DatabaseInitializer(connectionProvider).initialize();
        SqliteUserRepository users = new SqliteUserRepository(connectionProvider);
        SqliteCategoryRepository categories = new SqliteCategoryRepository(connectionProvider);
        SqliteArticleRepository articles = new SqliteArticleRepository(connectionProvider);
        ratings = new SqliteRatingRepository(connectionProvider);
        alice = users.save(RepositoryFixtures.unsavedAlice());
        bob = users.save(RepositoryFixtures.unsavedUser("bob", "bob@devconnect.local"));
        cara = users.save(RepositoryFixtures.unsavedUser("cara", "cara@devconnect.local"));
        Category sql = categories.findByName("SQL").orElseThrow();
        articleId = articles.insert(RepositoryFixtures.unsavedArticle(alice, sql));
    }

    @AfterEach
    void tearDown() {
        connectionProvider.close();
    }

    @Test
    void saveOrUpdateInsertsNewRatingAndReturnsPersistedId() throws SQLException {
        Rating saved = ratings.saveOrUpdate(new Rating(0, articleId, bob, 4, UPDATED_AT));

        assertEquals(1, countRatings());
        assertTrue(saved.id() > 0);
        assertEquals(4, saved.score());
        assertStoredRating(saved.id(), 4, UPDATED_AT.toString());
    }

    @Test
    void saveOrUpdateReplacesExistingRatingForSameUserAndArticle() throws SQLException {
        Rating first = ratings.saveOrUpdate(new Rating(0, articleId, bob, 4, UPDATED_AT));

        Rating updated = ratings.saveOrUpdate(new Rating(0, articleId, bob, 2, LATER_UPDATED_AT));
        RatingSummary summary = ratings.summaryFor(articleId);

        assertEquals(1, countRatings());
        assertEquals(first.id(), updated.id());
        assertEquals(2, updated.score());
        assertStoredRating(first.id(), 2, LATER_UPDATED_AT.toString());
        assertEquals(2.0, summary.averageScore().orElseThrow());
        assertEquals(1, summary.ratingCount());
    }

    @Test
    void summaryForReturnsNoneWhenArticleHasNoRatings() {
        RatingSummary summary = ratings.summaryFor(articleId);

        assertEquals(RatingSummary.none(), summary);
        assertTrue(summary.averageScore().isEmpty());
        assertEquals(0, summary.ratingCount());
    }

    @Test
    void summaryForAveragesFourAndFiveToFourPointFive() {
        ratings.saveOrUpdate(new Rating(0, articleId, bob, 4, UPDATED_AT));
        ratings.saveOrUpdate(new Rating(0, articleId, cara, 5, UPDATED_AT));

        RatingSummary summary = ratings.summaryFor(articleId);

        assertEquals(4.5, summary.averageScore().orElseThrow());
        assertEquals(2, summary.ratingCount());
    }

    @Test
    void summaryForRoundsAverageToOneDecimalPlace() {
        ratings.saveOrUpdate(new Rating(0, articleId, alice, 4, UPDATED_AT));
        ratings.saveOrUpdate(new Rating(0, articleId, bob, 4, UPDATED_AT));
        ratings.saveOrUpdate(new Rating(0, articleId, cara, 5, UPDATED_AT));

        RatingSummary summary = ratings.summaryFor(articleId);

        assertEquals(4.3, summary.averageScore().orElseThrow());
        assertEquals(3, summary.ratingCount());
    }

    @Test
    void ratingsOutOfRangeRejectedByDatabaseCheckConstraint() {
        assertThrows(SQLException.class, () -> insertRatingDirectly(0));
        assertThrows(SQLException.class, () -> insertRatingDirectly(6));
    }

    @Test
    void duplicateArticleUserInsertRejectedByDatabaseUniqueConstraint() throws SQLException {
        insertRatingDirectly(4);

        assertThrows(SQLException.class, () -> insertRatingDirectly(5));
        assertEquals(1, countRatings());
    }

    private void insertRatingDirectly(int score) throws SQLException {
        String sql = """
                INSERT INTO ratings (article_id, user_id, score, updated_at)
                VALUES (?, ?, ?, ?)
                """;
        try (PreparedStatement statement = connectionProvider.connection().prepareStatement(sql)) {
            statement.setInt(1, articleId);
            statement.setInt(2, bob.id());
            statement.setInt(3, score);
            statement.setString(4, UPDATED_AT.toString());
            statement.executeUpdate();
        }
    }

    private int countRatings() throws SQLException {
        try (PreparedStatement statement =
                        connectionProvider.connection().prepareStatement("SELECT COUNT(*) FROM ratings");
                ResultSet resultSet = statement.executeQuery()) {
            assertTrue(resultSet.next());
            return resultSet.getInt(1);
        }
    }

    private void assertStoredRating(int ratingId, int score, String updatedAt) throws SQLException {
        String sql = "SELECT score, updated_at FROM ratings WHERE id = ?";
        try (PreparedStatement statement = connectionProvider.connection().prepareStatement(sql)) {
            statement.setInt(1, ratingId);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                assertEquals(score, resultSet.getInt("score"));
                assertEquals(updatedAt, resultSet.getString("updated_at"));
            }
        }
    }
}
