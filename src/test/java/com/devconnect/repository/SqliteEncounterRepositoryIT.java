package com.devconnect.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Category;
import com.devconnect.domain.Encounter;
import com.devconnect.domain.Rating;
import com.devconnect.domain.User;
import com.devconnect.dto.ArticleSummary;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.DatabaseInitializer;
import com.devconnect.repository.sqlite.SqliteArticleRepository;
import com.devconnect.repository.sqlite.SqliteCategoryRepository;
import com.devconnect.repository.sqlite.SqliteEncounterRepository;
import com.devconnect.repository.sqlite.SqliteRatingRepository;
import com.devconnect.repository.sqlite.SqliteUserRepository;
import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SqliteEncounterRepositoryIT {

    private static final LocalDate ENCOUNTERED_ON = LocalDate.of(2026, 12, 21);
    private static final LocalDate NEXT_DAY = LocalDate.of(2026, 12, 22);
    private static final LocalDateTime RATED_AT = LocalDateTime.of(2026, 12, 21, 11, 0);

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private SqliteEncounterRepository encounters;
    private SqliteArticleRepository articles;
    private SqliteRatingRepository ratings;
    private User alice;
    private User bob;
    private User cara;
    private Category sql;
    private Category java;
    private int articleId;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("encounter-repository-it.db"));
        new DatabaseInitializer(connectionProvider).initialize();
        SqliteUserRepository users = new SqliteUserRepository(connectionProvider);
        SqliteCategoryRepository categories = new SqliteCategoryRepository(connectionProvider);
        articles = new SqliteArticleRepository(connectionProvider);
        encounters = new SqliteEncounterRepository(connectionProvider);
        ratings = new SqliteRatingRepository(connectionProvider);
        alice = users.save(RepositoryFixtures.unsavedAlice());
        bob = users.save(RepositoryFixtures.unsavedUser("bob", "bob@devconnect.local"));
        cara = users.save(RepositoryFixtures.unsavedUser("cara", "cara@devconnect.local"));
        sql = categories.findByName("SQL").orElseThrow();
        java = categories.findByName("Java").orElseThrow();
        articleId = articles.insert(RepositoryFixtures.unsavedArticle(alice, sql));
    }

    @AfterEach
    void tearDown() {
        connectionProvider.close();
    }

    @Test
    void addIfAbsentInsertsFirstEncounterAndReturnsTrue() throws SQLException {
        boolean added = encounters.addIfAbsent(new Encounter(0, articleId, bob, ENCOUNTERED_ON));

        assertTrue(added);
        assertEquals(1, countEncounters());
        assertEquals(ENCOUNTERED_ON.toString(), storedEncounteredOn());
    }

    @Test
    void addIfAbsentIgnoresDuplicateSameArticleUserAndDayAndReturnsFalse() throws SQLException {
        encounters.addIfAbsent(new Encounter(0, articleId, bob, ENCOUNTERED_ON));

        boolean added = encounters.addIfAbsent(new Encounter(0, articleId, bob, ENCOUNTERED_ON));

        assertFalse(added);
        assertEquals(1, countEncounters());
        assertEquals(1, encounters.countFor(articleId));
    }

    @Test
    void addIfAbsentAllowsSameUserOnNextDay() throws SQLException {
        encounters.addIfAbsent(new Encounter(0, articleId, bob, ENCOUNTERED_ON));

        boolean added = encounters.addIfAbsent(new Encounter(0, articleId, bob, NEXT_DAY));

        assertTrue(added);
        assertEquals(2, countEncounters());
        assertEquals(2, encounters.countFor(articleId));
    }

    @Test
    void addIfAbsentAllowsDifferentUsersOnSameDay() throws SQLException {
        encounters.addIfAbsent(new Encounter(0, articleId, bob, ENCOUNTERED_ON));

        boolean added = encounters.addIfAbsent(new Encounter(0, articleId, cara, ENCOUNTERED_ON));

        assertTrue(added);
        assertEquals(2, countEncounters());
        assertEquals(2, encounters.countFor(articleId));
    }

    @Test
    void countForReturnsZeroWhenNoEncountersExist() {
        int count = encounters.countFor(articleId);

        assertEquals(0, count);
    }

    @Test
    void directDuplicateInsertRejectedByDatabaseUniqueConstraint() throws SQLException {
        insertEncounterDirectly(articleId, bob.id(), ENCOUNTERED_ON.toString());

        assertThrows(
                SQLException.class,
                () -> insertEncounterDirectly(articleId, bob.id(), ENCOUNTERED_ON.toString()));
        assertEquals(1, countEncounters());
    }

    @Test
    void frequentProblemsExcludesZeroCountOrdersByCountDescThenTitleAscWithoutRatingMultiplication() {
        int unusedId = articles.insert(RepositoryFixtures.unsavedArticle("Unused article", alice, sql));
        int betaId = articles.insert(RepositoryFixtures.unsavedArticle("beta leak", alice, sql));
        int alphaId = articles.insert(RepositoryFixtures.unsavedArticle("Alpha deadlock", alice, sql));
        int topId = articles.insert(RepositoryFixtures.unsavedArticle("Nightly batch deadlock", alice, sql));
        encounters.addIfAbsent(new Encounter(0, betaId, bob, ENCOUNTERED_ON));
        encounters.addIfAbsent(new Encounter(0, alphaId, bob, ENCOUNTERED_ON));
        encounters.addIfAbsent(new Encounter(0, topId, bob, ENCOUNTERED_ON));
        encounters.addIfAbsent(new Encounter(0, topId, cara, ENCOUNTERED_ON));
        ratings.saveOrUpdate(new Rating(0, topId, bob, 4, RATED_AT));
        ratings.saveOrUpdate(new Rating(0, topId, cara, 5, RATED_AT));

        List<ArticleSummary> frequent = encounters.frequentProblems();

        assertEquals(3, frequent.size());
        assertEquals(
                List.of("Nightly batch deadlock", "Alpha deadlock", "beta leak"),
                frequent.stream().map(ArticleSummary::title).toList());
        assertEquals(2, frequent.getFirst().encounterCount());
        assertEquals(2, frequent.getFirst().ratingCount());
        assertEquals(Optional.of(4.5), frequent.getFirst().averageRating());
        assertEquals(0, encounters.countFor(unusedId));
    }

    @Test
    void frequentProblemsInCategoryFiltersToRequestedCategory() {
        int javaArticleId = articles.insert(RepositoryFixtures.unsavedArticle("Java leak", alice, java));
        encounters.addIfAbsent(new Encounter(0, articleId, bob, ENCOUNTERED_ON));
        encounters.addIfAbsent(new Encounter(0, javaArticleId, bob, ENCOUNTERED_ON));

        List<ArticleSummary> frequent = encounters.frequentProblemsInCategory(sql.id());

        assertEquals(1, frequent.size());
        assertEquals(articleId, frequent.getFirst().id());
        assertEquals("Nightly batch deadlock", frequent.getFirst().title());
        assertEquals("SQL", frequent.getFirst().technology());
    }

    private void insertEncounterDirectly(int encounteredArticleId, int userId, String encounteredOn)
            throws SQLException {
        String sqlText = "INSERT INTO encounters (article_id, user_id, encountered_on) VALUES (?, ?, ?)";
        try (PreparedStatement statement = connectionProvider.connection().prepareStatement(sqlText)) {
            statement.setInt(1, encounteredArticleId);
            statement.setInt(2, userId);
            statement.setString(3, encounteredOn);
            statement.executeUpdate();
        }
    }

    private int countEncounters() throws SQLException {
        try (PreparedStatement statement =
                        connectionProvider.connection().prepareStatement("SELECT COUNT(*) FROM encounters");
                ResultSet resultSet = statement.executeQuery()) {
            assertTrue(resultSet.next());
            return resultSet.getInt(1);
        }
    }

    private String storedEncounteredOn() throws SQLException {
        String sqlText = "SELECT encountered_on FROM encounters WHERE article_id = ? AND user_id = ?";
        try (PreparedStatement statement = connectionProvider.connection().prepareStatement(sqlText)) {
            statement.setInt(1, articleId);
            statement.setInt(2, bob.id());
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getString("encountered_on");
            }
        }
    }
}
