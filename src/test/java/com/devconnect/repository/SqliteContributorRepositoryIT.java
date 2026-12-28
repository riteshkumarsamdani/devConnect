package com.devconnect.repository;

import java.time.Clock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Category;
import com.devconnect.domain.User;
import com.devconnect.exception.DataAccessException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.DatabaseInitializer;
import com.devconnect.repository.sqlite.SqliteArticleRepository;
import com.devconnect.repository.sqlite.SqliteCategoryRepository;
import com.devconnect.repository.sqlite.SqliteContributorRepository;
import com.devconnect.repository.sqlite.SqliteUserRepository;
import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SqliteContributorRepositoryIT {

    private static final int UNKNOWN_ID = 999;

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private SqliteContributorRepository contributors;
    private User alice;
    private User bob;
    private User cara;
    private int articleId;
    private int otherArticleId;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("contributor-repository-it.db"));
        new DatabaseInitializer(connectionProvider).initialize();
        SqliteUserRepository users = new SqliteUserRepository(connectionProvider);
        SqliteCategoryRepository categories = new SqliteCategoryRepository(connectionProvider);
        SqliteArticleRepository articles = new SqliteArticleRepository(connectionProvider);
        contributors = new SqliteContributorRepository(connectionProvider, Clock.systemUTC());
        alice = users.save(RepositoryFixtures.unsavedAlice());
        bob = users.save(RepositoryFixtures.unsavedUser("bob", "bob@devconnect.local"));
        cara = users.save(RepositoryFixtures.unsavedUser("cara", "cara@devconnect.local"));
        Category sql = categories.findByName("SQL").orElseThrow();
        articleId = articles.insert(RepositoryFixtures.unsavedArticle(alice, sql));
        otherArticleId = articles.insert(RepositoryFixtures.unsavedArticle("Cache stampede", bob, sql));
    }

    @AfterEach
    void tearDown() {
        connectionProvider.close();
    }

    @Test
    void addIfAbsentPersistsANewContributor() throws SQLException {
        contributors.addIfAbsent(articleId, bob.id());

        List<User> listed = contributors.findByArticle(articleId);

        assertEquals(1, listed.size());
        assertEquals(bob, listed.getFirst());
        assertEquals(1, contributorCount(articleId));
        assertFalse(connectionProvider.connection().isClosed());
    }

    @Test
    void addingTheSameContributorTwiceDoesNotCreateADuplicate() throws SQLException {
        contributors.addIfAbsent(articleId, bob.id());

        contributors.addIfAbsent(articleId, bob.id());

        assertEquals(1, contributors.findByArticle(articleId).size());
        assertEquals(1, contributorCount(articleId));
    }

    @Test
    void differentContributorsCanBeAssociatedWithTheSameArticle() throws SQLException {
        contributors.addIfAbsent(articleId, bob.id());
        contributors.addIfAbsent(articleId, cara.id());

        List<User> listed = contributors.findByArticle(articleId);

        assertEquals(2, listed.size());
        assertTrue(listed.contains(bob));
        assertTrue(listed.contains(cara));
        assertEquals(2, contributorCount(articleId));
    }

    @Test
    void findByArticleReturnsOnlyContributorsForTheRequestedArticle() {
        contributors.addIfAbsent(articleId, bob.id());
        contributors.addIfAbsent(otherArticleId, cara.id());

        List<User> listed = contributors.findByArticle(articleId);

        assertEquals(List.of(bob), listed);
        assertEquals(List.of(cara), contributors.findByArticle(otherArticleId));
        assertTrue(contributors.findByArticle(UNKNOWN_ID).isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> listed.add(cara));
    }

    @Test
    void unknownArticleOrUserIsRejectedByForeignKeys() throws SQLException {
        DataAccessException unknownArticle = assertThrows(
                DataAccessException.class, () -> contributors.addIfAbsent(UNKNOWN_ID, bob.id()));
        DataAccessException unknownUser = assertThrows(
                DataAccessException.class, () -> contributors.addIfAbsent(articleId, UNKNOWN_ID));

        assertSafeFailure(unknownArticle);
        assertSafeFailure(unknownUser);
        assertEquals(0, contributorCount(articleId));
    }

    @Test
    void databaseErrorsAreWrappedWithoutExposingSql() throws SQLException {
        dropContributorsTable();

        DataAccessException exception = assertThrows(
                DataAccessException.class, () -> contributors.findByArticle(articleId));

        assertSafeFailure(exception);
        assertEquals("Article contributors could not be loaded.", exception.getMessage());
    }

    private void assertSafeFailure(DataAccessException exception) {
        String message = exception.getMessage().toLowerCase();
        assertFalse(message.contains("select"));
        assertFalse(message.contains("insert"));
        assertFalse(message.contains("update"));
        assertFalse(message.contains("sqlite"));
        assertInstanceOf(SQLException.class, exception.getCause());
    }

    private int contributorCount(int requestedArticleId) throws SQLException {
        try (PreparedStatement statement = connectionProvider
                .connection()
                .prepareStatement("SELECT COUNT(*) FROM article_contributors WHERE article_id = ?")) {
            statement.setInt(1, requestedArticleId);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getInt(1);
            }
        }
    }

    private void dropContributorsTable() throws SQLException {
        try (Statement statement = connectionProvider.connection().createStatement()) {
            statement.execute("DROP TABLE article_contributors");
        }
    }
}
