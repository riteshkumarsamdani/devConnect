package com.devconnect.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.Category;
import com.devconnect.domain.CodeSnippet;
import com.devconnect.domain.Solution;
import com.devconnect.domain.Tag;
import com.devconnect.domain.User;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.AdminArticleItem;
import com.devconnect.dto.AuthoredArticleItem;
import com.devconnect.dto.ReviewQueueItem;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.DatabaseInitializer;
import com.devconnect.repository.sqlite.SqliteArticleRepository;
import com.devconnect.repository.sqlite.SqliteCategoryRepository;
import com.devconnect.repository.sqlite.SqliteTagRepository;
import com.devconnect.repository.sqlite.SqliteUserRepository;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SqliteArticleRepositoryIT {

    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 21, 10, 0);
    private static final LocalDateTime UPDATED_AT = LocalDateTime.of(2026, 12, 22, 11, 30);
    private static final int UNKNOWN_ID = 999;

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private SqliteArticleRepository articles;
    private User alice;
    private User bob;
    private Category sql;
    private Tag deadlock;
    private Tag locking;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("article-repository-it.db"));
        new DatabaseInitializer(connectionProvider).initialize();
        SqliteUserRepository users = new SqliteUserRepository(connectionProvider);
        SqliteCategoryRepository categories = new SqliteCategoryRepository(connectionProvider);
        SqliteTagRepository tags = new SqliteTagRepository(connectionProvider);
        articles = new SqliteArticleRepository(connectionProvider);
        alice = users.save(RepositoryFixtures.unsavedAlice());
        bob = users.save(RepositoryFixtures.unsavedUser("bob", "bob@devconnect.local"));
        sql = categories.findByName("SQL").orElseThrow();
        deadlock = tags.findOrCreate("deadlock");
        locking = tags.findOrCreate("locking");
    }

    @AfterEach
    void tearDown() {
        connectionProvider.close();
    }

    @Test
    void insertAndFindByIdRoundTripTheWholeAggregate() throws SQLException {
        Article incoming = articleWithTwoSolutionsSnippetAndTags(alice, sql, Set.of(bob));

        int articleId = articles.insert(incoming);
        Article loaded = articles.findById(articleId).orElseThrow();

        assertEquals(1, articleId);
        assertAggregateFields(incoming, loaded, articleId);
        assertStoredAggregate(articleId);
        assertFalse(connectionProvider.connection().isClosed());
    }

    @Test
    void findByIdReturnsEmptyWhenTheArticleDoesNotExist() {
        assertTrue(articles.findById(UNKNOWN_ID).isEmpty());
    }

    @Test
    void unknownCategoryIsRejectedInsideATransactionAndLeavesNoRows() throws SQLException {
        Article invalid = articleWithTwoSolutionsSnippetAndTags(
                alice, new Category(UNKNOWN_ID, "Unknown"), Set.of(bob));

        DataAccessException exception = assertThrows(
                DataAccessException.class, () -> insertInTransaction(invalid));

        assertSafeFailure(exception);
        assertNoArticleRowsRemain();
    }

    @Test
    void unknownTagIsRejectedInsideATransactionAndLeavesNoPartialChildren() throws SQLException {
        Article invalid = article(
                "Broken tags",
                alice,
                sql,
                VerificationStatus.UNVERIFIED,
                CREATED_AT,
                List.of(solutionWithoutSnippet(alice)),
                List.of(new Tag(UNKNOWN_ID, "missing-tag")),
                Set.of());

        DataAccessException exception = assertThrows(
                DataAccessException.class, () -> insertInTransaction(invalid));

        assertSafeFailure(exception);
        assertNoArticleRowsRemain();
    }

    @Test
    void updateContentChangesOnlyTheIntendedArticleColumns() throws SQLException {
        int articleId = articles.insert(articleWithTwoSolutionsSnippetAndTags(alice, sql, Set.of(bob)));
        Article stored = articles.findById(articleId).orElseThrow();
        Article edited = editedContent(stored);

        articles.updateContent(edited);
        Article loaded = articles.findById(articleId).orElseThrow();

        assertEquals("Retry with a lock timeout", loaded.title());
        assertEquals("The batch still deadlocks.", loaded.problemDescription());
        assertEquals("PostgreSQL 17", loaded.environment());
        assertEquals("Timeouts were disabled.", loaded.rootCause());
        assertEquals("Retry after locking the parent.", loaded.troubleshootingSteps());
        assertEquals(VerificationStatus.VERIFIED, loaded.status());
        assertEquals(2, loaded.currentVersion());
        assertEquals(UPDATED_AT, loaded.updatedAt());
        assertEquals(stored.category(), loaded.category());
        assertEquals(stored.author(), loaded.author());
        assertEquals(stored.createdAt(), loaded.createdAt());
        assertEquals(stored.solutions().size(), loaded.solutions().size());
        assertEquals(stored.tags(), loaded.tags());
        assertEquals(stored.contributors(), loaded.contributors());
        assertEquals(alice.id(), storedAuthorId(articleId));
        assertEquals("Retry with a lock timeout", storedTitle(articleId));
        assertEquals("VERIFIED", storedStatus(articleId));
    }

    @Test
    void addSolutionPersistsASolutionOnTheExistingArticle() throws SQLException {
        int articleId = articles.insert(articleWithTwoSolutionsSnippetAndTags(alice, sql, Set.of()));
        Solution extra = new Solution(
                0,
                "Serialize the updates",
                "Run the jobs one after another.",
                bob,
                UPDATED_AT,
                List.of());

        Solution saved = articles.addSolution(articleId, extra);
        Article loaded = articles.findById(articleId).orElseThrow();

        assertTrue(saved.id() > 0);
        assertEquals(3, loaded.solutions().size());
        assertEquals("Serialize the updates", loaded.solutions().getLast().title());
        assertEquals(bob, loaded.solutions().getLast().createdBy());
        assertEquals(3, solutionCount(articleId));
        assertEquals("Serialize the updates", storedSolutionTitle(saved.id()));
    }

    @Test
    void addSnippetPersistsTheSnippetOnTheRequestedSolution() throws SQLException {
        int articleId = articles.insert(articleWithTwoSolutionsSnippetAndTags(alice, sql, Set.of()));
        Article stored = articles.findById(articleId).orElseThrow();
        int secondSolutionId = stored.solutions().get(1).id();
        CodeSnippet snippet = new CodeSnippet(0, "Java", "lock.lock();", "Hold the parent lock.");

        CodeSnippet saved = articles.addSnippet(secondSolutionId, snippet);
        Article loaded = articles.findById(articleId).orElseThrow();

        assertTrue(saved.id() > 0);
        assertEquals(1, loaded.solutions().getFirst().snippets().size());
        assertEquals(1, loaded.solutions().get(1).snippets().size());
        assertEquals("Java", loaded.solutions().get(1).snippets().getFirst().language());
        assertEquals("lock.lock();", storedSnippetCode(saved.id()));
        assertEquals(secondSolutionId, storedSnippetSolutionId(saved.id()));
    }

    @Test
    void updateSolutionChangesTitleAndExplanationOnly() throws SQLException {
        int articleId = articles.insert(articleWithTwoSolutionsSnippetAndTags(alice, sql, Set.of()));
        Solution original = articles.findById(articleId).orElseThrow().solutions().getFirst();
        Solution edited = new Solution(
                original.id(),
                "Use a single lock order",
                "Always lock parent, then child.",
                bob,
                UPDATED_AT,
                original.snippets());

        articles.updateSolution(edited);
        Solution loaded = articles.findById(articleId).orElseThrow().solutions().getFirst();

        assertEquals("Use a single lock order", loaded.title());
        assertEquals("Always lock parent, then child.", loaded.explanation());
        assertEquals(original.createdBy(), loaded.createdBy());
        assertEquals(original.createdAt(), loaded.createdAt());
        assertEquals(1, loaded.snippets().size());
        assertEquals(original.snippets().getFirst().id(), loaded.snippets().getFirst().id());
        assertEquals("Use a single lock order", storedSolutionTitle(original.id()));
        assertEquals(alice.id(), storedSolutionAuthorId(original.id()));
    }

    @Test
    void addTagLinksTagAndIgnoresDuplicateLink() throws SQLException {
        int articleId = articles.insert(namedArticle("Tagged article", alice, CREATED_AT, VerificationStatus.UNVERIFIED));
        Tag postgres = new Tag(0, "postgres");

        articles.addTag(articleId, postgres);
        Article loaded = articles.findById(articleId).orElseThrow();
        articles.addTag(articleId, postgres);
        Article reloaded = articles.findById(articleId).orElseThrow();

        assertEquals(2, loaded.tags().size());
        assertTrue(loaded.tags().stream().anyMatch(tag -> tag.name().equals("postgres")));
        assertEquals(2, reloaded.tags().size());
        assertEquals(1, reloaded.tags().stream().filter(tag -> tag.name().equals("postgres")).count());
        assertEquals(2, tagLinkCount(articleId));
    }

    @Test
    void addTagThrowsNotFoundForMissingArticle() {
        NotFoundException exception = assertThrows(
                NotFoundException.class, () -> articles.addTag(UNKNOWN_ID, new Tag(0, "postgres")));

        assertEquals("Article 999 was not found.", exception.getMessage());
    }

    @Test
    void findByAuthorReturnsOnlyThatAuthorsItemsInIdOrder() {
        int firstId = articles.insert(
                namedArticle("Alice first", alice, CREATED_AT, VerificationStatus.UNVERIFIED));
        articles.insert(namedArticle("Bob article", bob, CREATED_AT, VerificationStatus.UNVERIFIED));
        int secondId = articles.insert(
                namedArticle("Alice second", alice, UPDATED_AT, VerificationStatus.VERIFIED));

        List<AuthoredArticleItem> aliceArticles = articles.findByAuthor(alice.id());

        assertEquals(2, aliceArticles.size());
        assertEquals(
                new AuthoredArticleItem(firstId, "Alice first", "SQL", VerificationStatus.UNVERIFIED, 1),
                aliceArticles.getFirst());
        assertEquals(
                new AuthoredArticleItem(secondId, "Alice second", "SQL", VerificationStatus.VERIFIED, 1),
                aliceArticles.get(1));
        assertThrows(UnsupportedOperationException.class, () -> aliceArticles.add(aliceArticles.getFirst()));
    }

    @Test
    void findAllReturnsEveryAdminItemInIdOrder() {
        int firstId = articles.insert(
                namedArticle("First article", alice, CREATED_AT, VerificationStatus.UNVERIFIED));
        int secondId = articles.insert(
                namedArticle("Second article", bob, UPDATED_AT, VerificationStatus.VERIFIED));

        List<AdminArticleItem> listed = articles.findAll();

        assertEquals(2, listed.size());
        assertEquals(
                new AdminArticleItem(
                        firstId, "First article", "SQL", VerificationStatus.UNVERIFIED, alice.fullName(), 1),
                listed.getFirst());
        assertEquals(
                new AdminArticleItem(
                        secondId, "Second article", "SQL", VerificationStatus.VERIFIED, bob.fullName(), 1),
                listed.get(1));
    }

    @Test
    void findUnverifiedReturnsOnlyUnverifiedReviewQueueItemsOldestFirst() {
        int verifiedId = articles.insert(namedArticle("Verified article", alice, CREATED_AT, VerificationStatus.VERIFIED));
        int laterId = articles.insert(namedArticle("Later unverified", alice, UPDATED_AT, VerificationStatus.UNVERIFIED));
        int earlierId =
                articles.insert(namedArticle("Earlier unverified", bob, CREATED_AT, VerificationStatus.UNVERIFIED));

        List<ReviewQueueItem> unverified = articles.findUnverified(UNKNOWN_ID);

        assertEquals(2, unverified.size());
        assertEquals(
                new ReviewQueueItem(earlierId, "Earlier unverified", "SQL", bob.fullName(), 1, CREATED_AT),
                unverified.getFirst());
        assertEquals(
                new ReviewQueueItem(laterId, "Later unverified", "SQL", alice.fullName(), 1, UPDATED_AT),
                unverified.get(1));
        assertTrue(unverified.stream().noneMatch(item -> item.id() == verifiedId));
        assertTrue(unverified.stream().noneMatch(item -> item.title().equals("Verified article")));
    }

    @Test
    void findUnverifiedOmitsArticlesAuthoredByTheReviewer() {
        int aliceArticle = articles.insert(
                namedArticle("Alice unverified", alice, CREATED_AT, VerificationStatus.UNVERIFIED));
        int bobArticle = articles.insert(
                namedArticle("Bob unverified", bob, UPDATED_AT, VerificationStatus.UNVERIFIED));

        List<ReviewQueueItem> unverified = articles.findUnverified(alice.id());

        assertEquals(1, unverified.size());
        assertEquals(bobArticle, unverified.getFirst().id());
        assertTrue(unverified.stream().noneMatch(item -> item.id() == aliceArticle));
    }

    @Test
    void updateVerificationStatusChangesOnlyStatus() throws SQLException {
        int articleId = articles.insert(
                namedArticle("Nightly batch deadlock", alice, CREATED_AT, VerificationStatus.UNVERIFIED));
        Article stored = articles.findById(articleId).orElseThrow();

        articles.updateVerificationStatus(articleId, VerificationStatus.VERIFIED);
        Article loaded = articles.findById(articleId).orElseThrow();

        assertEquals(VerificationStatus.VERIFIED, loaded.status());
        assertEquals(stored.title(), loaded.title());
        assertEquals(stored.currentVersion(), loaded.currentVersion());
        assertEquals(stored.updatedAt(), loaded.updatedAt());
        assertEquals(stored.author().id(), loaded.author().id());
        assertEquals("Nightly batch deadlock", storedTitle(articleId));
        assertEquals(1, storedCurrentVersion(articleId));
        assertEquals(CREATED_AT.toString(), storedUpdatedAt(articleId));
        assertEquals(alice.id(), storedAuthorId(articleId));
        assertEquals("VERIFIED", storedStatus(articleId));
    }

    @Test
    void updateVerificationStatusThrowsNotFoundForMissingArticle() {
        NotFoundException exception = assertThrows(
                NotFoundException.class,
                () -> articles.updateVerificationStatus(UNKNOWN_ID, VerificationStatus.VERIFIED));

        assertEquals("Article 999 was not found.", exception.getMessage());
    }

    @Test
    void missingArticlesAndSolutionsAreRejectedOnWrite() {
        Article missing = namedArticle("Missing", alice, CREATED_AT, VerificationStatus.UNVERIFIED);
        Article missingWithId = withId(missing, UNKNOWN_ID);

        assertThrows(NotFoundException.class, () -> articles.updateContent(missingWithId));
        assertThrows(NotFoundException.class, () -> articles.addSolution(UNKNOWN_ID, solutionWithoutSnippet(alice)));
        assertThrows(
                NotFoundException.class,
                () -> articles.addSnippet(UNKNOWN_ID, new CodeSnippet(0, "SQL", "SELECT 1;", "")));
        assertThrows(
                NotFoundException.class,
                () -> articles.updateSolution(new Solution(
                        UNKNOWN_ID,
                        "Missing",
                        "Missing explanation.",
                        alice,
                        CREATED_AT,
                        List.of())));
    }

    @Test
    void insertAssignsGeneratedIdsToSolutionsAndSnippets() {
        int articleId = articles.insert(articleWithTwoSolutionsSnippetAndTags(alice, sql, Set.of()));

        Article loaded = articles.findById(articleId).orElseThrow();

        assertTrue(loaded.solutions().getFirst().id() > 0);
        assertTrue(loaded.solutions().get(1).id() > loaded.solutions().getFirst().id());
        assertTrue(loaded.solutions().getFirst().snippets().getFirst().id() > 0);
    }

    @Test
    void databaseErrorsAreWrappedWithoutExposingSql() throws SQLException {
        dropArticlesTable();

        DataAccessException exception = assertThrows(DataAccessException.class, articles::findAll);

        assertSafeFailure(exception);
        assertEquals("Articles could not be loaded.", exception.getMessage());
    }

    private void assertAggregateFields(Article incoming, Article loaded, int articleId) {
        assertEquals(articleId, loaded.id());
        assertEquals(incoming.title(), loaded.title());
        assertEquals(incoming.category(), loaded.category());
        assertEquals(incoming.problemDescription(), loaded.problemDescription());
        assertEquals(incoming.environment(), loaded.environment());
        assertEquals(incoming.rootCause(), loaded.rootCause());
        assertEquals(incoming.troubleshootingSteps(), loaded.troubleshootingSteps());
        assertEquals(incoming.status(), loaded.status());
        assertEquals(incoming.author(), loaded.author());
        assertEquals(incoming.currentVersion(), loaded.currentVersion());
        assertEquals(incoming.createdAt(), loaded.createdAt());
        assertEquals(incoming.updatedAt(), loaded.updatedAt());
        assertEquals(2, loaded.solutions().size());
        assertEquals("Lock tables in a fixed order", loaded.solutions().getFirst().title());
        assertEquals("Acquire locks from parent to child.", loaded.solutions().getFirst().explanation());
        assertEquals(alice, loaded.solutions().getFirst().createdBy());
        assertEquals(CREATED_AT, loaded.solutions().getFirst().createdAt());
        assertEquals(1, loaded.solutions().getFirst().snippets().size());
        assertEquals("SQL", loaded.solutions().getFirst().snippets().getFirst().language());
        assertEquals("LOCK TABLE parent;", loaded.solutions().getFirst().snippets().getFirst().codeText());
        assertEquals("Lock parent first.", loaded.solutions().getFirst().snippets().getFirst().explanation());
        assertEquals("Retry the failed update", loaded.solutions().get(1).title());
        assertTrue(loaded.solutions().get(1).snippets().isEmpty());
        assertEquals(List.of(deadlock, locking), loaded.tags());
        assertEquals(1, loaded.contributors().size());
        assertTrue(loaded.contributors().contains(bob));
    }

    private void assertStoredAggregate(int articleId) throws SQLException {
        assertEquals("Nightly batch deadlock", storedTitle(articleId));
        assertEquals(sql.id(), storedCategoryId(articleId));
        assertEquals(alice.id(), storedAuthorId(articleId));
        assertEquals(2, solutionCount(articleId));
        assertEquals(1, snippetCount(articleId));
        assertEquals(2, tagLinkCount(articleId));
        assertEquals(1, contributorCount(articleId));
    }

    private void assertNoArticleRowsRemain() throws SQLException {
        assertEquals(0, count("SELECT COUNT(*) FROM articles"));
        assertEquals(0, count("SELECT COUNT(*) FROM solutions"));
        assertEquals(0, count("SELECT COUNT(*) FROM code_snippets"));
        assertEquals(0, count("SELECT COUNT(*) FROM article_tags"));
        assertEquals(0, count("SELECT COUNT(*) FROM article_contributors"));
    }

    private void assertSafeFailure(DataAccessException exception) {
        String message = exception.getMessage().toLowerCase();
        assertFalse(message.contains("select"));
        assertFalse(message.contains("insert"));
        assertFalse(message.contains("update"));
        assertFalse(message.contains("sqlite"));
        assertInstanceOf(SQLException.class, exception.getCause());
    }

    private void insertInTransaction(Article article) {
        try {
            Connection connection = connectionProvider.connection();
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                articles.insert(article);
                connection.commit();
            } catch (RuntimeException failure) {
                connection.rollback();
                throw failure;
            } finally {
                connection.setAutoCommit(previousAutoCommit);
            }
        } catch (SQLException exception) {
            throw new DataAccessException("The article transaction could not be completed.", exception);
        }
    }

    private Article articleWithTwoSolutionsSnippetAndTags(User author, Category category, Set<User> contributors) {
        return article(
                "Nightly batch deadlock",
                author,
                category,
                VerificationStatus.UNVERIFIED,
                CREATED_AT,
                List.of(
                        new Solution(
                                0,
                                "Lock tables in a fixed order",
                                "Acquire locks from parent to child.",
                                author,
                                CREATED_AT,
                                List.of(new CodeSnippet(0, "SQL", "LOCK TABLE parent;", "Lock parent first."))),
                        new Solution(
                                0,
                                "Retry the failed update",
                                "Retry after the other transaction finishes.",
                                author,
                                CREATED_AT,
                                List.of())),
                List.of(deadlock, locking),
                contributors);
    }

    private Article namedArticle(String title, User author, LocalDateTime updatedAt, VerificationStatus status) {
        return article(
                title,
                author,
                sql,
                status,
                updatedAt,
                List.of(solutionWithoutSnippet(author)),
                List.of(deadlock),
                Set.of());
    }

    private Article editedContent(Article stored) {
        return new Article(
                stored.id(),
                "Retry with a lock timeout",
                stored.category(),
                "The batch still deadlocks.",
                "PostgreSQL 17",
                "Timeouts were disabled.",
                "Retry after locking the parent.",
                VerificationStatus.VERIFIED,
                stored.author(),
                2,
                stored.createdAt(),
                UPDATED_AT,
                stored.solutions(),
                stored.tags(),
                stored.contributors());
    }

    private static Article article(
            String title,
            User author,
            Category category,
            VerificationStatus status,
            LocalDateTime updatedAt,
            List<Solution> solutions,
            List<Tag> tags,
            Set<User> contributors) {
        return new Article(
                0,
                title,
                category,
                "Two updates wait on each other.",
                "PostgreSQL 16",
                "Lock order differs between jobs.",
                "Lock the parent row first.",
                status,
                author,
                1,
                CREATED_AT,
                updatedAt,
                solutions,
                tags,
                contributors);
    }

    private static Article withId(Article article, int articleId) {
        return new Article(
                articleId,
                article.title(),
                article.category(),
                article.problemDescription(),
                article.environment(),
                article.rootCause(),
                article.troubleshootingSteps(),
                article.status(),
                article.author(),
                article.currentVersion(),
                article.createdAt(),
                article.updatedAt(),
                article.solutions(),
                article.tags(),
                article.contributors());
    }

    private static Solution solutionWithoutSnippet(User author) {
        return new Solution(
                0,
                "Lock tables in a fixed order",
                "Acquire locks from parent to child.",
                author,
                CREATED_AT,
                List.of());
    }

    private int storedCategoryId(int articleId) throws SQLException {
        return storedInt(articleId, "SELECT category_id FROM articles WHERE id = ?");
    }

    private int storedAuthorId(int articleId) throws SQLException {
        return storedInt(articleId, "SELECT author_id FROM articles WHERE id = ?");
    }

    private String storedTitle(int articleId) throws SQLException {
        return storedString(articleId, "SELECT title FROM articles WHERE id = ?");
    }

    private String storedStatus(int articleId) throws SQLException {
        return storedString(articleId, "SELECT verification_status FROM articles WHERE id = ?");
    }

    private int storedCurrentVersion(int articleId) throws SQLException {
        return storedInt(articleId, "SELECT current_version FROM articles WHERE id = ?");
    }

    private String storedUpdatedAt(int articleId) throws SQLException {
        return storedString(articleId, "SELECT updated_at FROM articles WHERE id = ?");
    }

    private String storedSolutionTitle(int solutionId) throws SQLException {
        return storedString(solutionId, "SELECT title FROM solutions WHERE id = ?");
    }

    private int storedSolutionAuthorId(int solutionId) throws SQLException {
        return storedInt(solutionId, "SELECT created_by FROM solutions WHERE id = ?");
    }

    private String storedSnippetCode(int snippetId) throws SQLException {
        return storedString(snippetId, "SELECT code_text FROM code_snippets WHERE id = ?");
    }

    private int storedSnippetSolutionId(int snippetId) throws SQLException {
        return storedInt(snippetId, "SELECT solution_id FROM code_snippets WHERE id = ?");
    }

    private int solutionCount(int articleId) throws SQLException {
        return storedInt(articleId, "SELECT COUNT(*) FROM solutions WHERE article_id = ?");
    }

    private int snippetCount(int articleId) throws SQLException {
        return storedInt(
                articleId,
                """
                SELECT COUNT(*)
                FROM code_snippets cs
                JOIN solutions s ON s.id = cs.solution_id
                WHERE s.article_id = ?
                """);
    }

    private int tagLinkCount(int articleId) throws SQLException {
        return storedInt(articleId, "SELECT COUNT(*) FROM article_tags WHERE article_id = ?");
    }

    private int contributorCount(int articleId) throws SQLException {
        return storedInt(articleId, "SELECT COUNT(*) FROM article_contributors WHERE article_id = ?");
    }

    private int storedInt(int id, String sql) throws SQLException {
        try (PreparedStatement statement = connectionProvider.connection().prepareStatement(sql)) {
            statement.setInt(1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getInt(1);
            }
        }
    }

    private String storedString(int id, String sql) throws SQLException {
        try (PreparedStatement statement = connectionProvider.connection().prepareStatement(sql)) {
            statement.setInt(1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getString(1);
            }
        }
    }

    private int count(String sql) throws SQLException {
        try (Statement statement = connectionProvider.connection().createStatement();
                ResultSet resultSet = statement.executeQuery(sql)) {
            assertTrue(resultSet.next());
            return resultSet.getInt(1);
        }
    }

    private void dropArticlesTable() throws SQLException {
        try (Statement statement = connectionProvider.connection().createStatement()) {
            statement.execute("PRAGMA foreign_keys = OFF");
            statement.execute("DROP TABLE articles");
        }
    }
}
