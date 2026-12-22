package com.devconnect.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Category;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.domain.Verification;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.exception.DataAccessException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.DatabaseInitializer;
import com.devconnect.repository.sqlite.SqliteArticleRepository;
import com.devconnect.repository.sqlite.SqliteCategoryRepository;
import com.devconnect.repository.sqlite.SqliteUserRepository;
import com.devconnect.repository.sqlite.SqliteVerificationRepository;
import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SqliteVerificationRepositoryIT {

    private static final LocalDateTime REVIEWED_AT = LocalDateTime.of(2026, 12, 22, 14, 0);
    private static final LocalDateTime LATER_REVIEWED_AT = LocalDateTime.of(2026, 12, 22, 16, 30);
    private static final int UNKNOWN_ID = 999;

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private SqliteVerificationRepository verifications;
    private User alice;
    private User rita;
    private User sam;
    private int articleId;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("verification-repository-it.db"));
        new DatabaseInitializer(connectionProvider).initialize();
        SqliteUserRepository users = new SqliteUserRepository(connectionProvider);
        SqliteCategoryRepository categories = new SqliteCategoryRepository(connectionProvider);
        SqliteArticleRepository articles = new SqliteArticleRepository(connectionProvider);
        verifications = new SqliteVerificationRepository(connectionProvider);
        alice = users.save(RepositoryFixtures.unsavedAlice());
        rita = users.save(reviewer("rita", "rita@devconnect.local"));
        sam = users.save(reviewer("sam", "sam@devconnect.local"));
        Category sql = categories.findByName("SQL").orElseThrow();
        articleId = articles.insert(RepositoryFixtures.unsavedArticle(alice, sql));
    }

    @AfterEach
    void tearDown() {
        connectionProvider.close();
    }

    @Test
    void insertAndFindLatestRoundTripAVerification() throws SQLException {
        Verification saved = verifications.insert(unsavedVerification(
                rita, VerificationStatus.VERIFIED, "Reproduced the fix.", REVIEWED_AT));

        Verification loaded = verifications.findLatest(articleId).orElseThrow();

        assertEquals(1, saved.id());
        assertVerificationFields(saved, loaded);
        assertStoredVerification(saved);
        assertFalse(connectionProvider.connection().isClosed());
    }

    @Test
    void findLatestReturnsTheMostRecentVerification() {
        verifications.insert(unsavedVerification(
                rita, VerificationStatus.VERIFIED, "First review.", REVIEWED_AT));
        Verification latest = verifications.insert(unsavedVerification(
                sam, VerificationStatus.UNVERIFIED, "Returned after a regression.", LATER_REVIEWED_AT));

        Verification loaded = verifications.findLatest(articleId).orElseThrow();

        assertEquals(latest.id(), loaded.id());
        assertEquals(VerificationStatus.UNVERIFIED, loaded.status());
        assertEquals("Returned after a regression.", loaded.note());
        assertEquals(sam, loaded.reviewer());
        assertEquals(LATER_REVIEWED_AT, loaded.reviewedAt());
    }

    @Test
    void equalTimestampsPreferTheHigherVerificationId() {
        verifications.insert(new Verification(
                4, articleId, VerificationStatus.VERIFIED, rita, "Earlier row.", REVIEWED_AT));
        Verification laterId = verifications.insert(new Verification(
                7, articleId, VerificationStatus.UNVERIFIED, sam, "Later row.", REVIEWED_AT));

        Verification loaded = verifications.findLatest(articleId).orElseThrow();

        assertEquals(laterId.id(), loaded.id());
        assertEquals(7, loaded.id());
        assertEquals("Later row.", loaded.note());
        assertEquals(sam, loaded.reviewer());
    }

    @Test
    void missingVerificationReturnsEmpty() {
        assertTrue(verifications.findLatest(articleId).isEmpty());
        assertTrue(verifications.findLatest(UNKNOWN_ID).isEmpty());
    }

    @Test
    void insertPersistsAndReconstructsEveryDomainField() throws SQLException {
        Verification incoming = new Verification(
                0,
                articleId,
                VerificationStatus.VERIFIED,
                rita,
                "Lock order is now consistent.",
                REVIEWED_AT);

        Verification saved = verifications.insert(incoming);
        Verification loaded = verifications.findLatest(articleId).orElseThrow();

        assertEquals(saved.id(), loaded.id());
        assertEquals(articleId, loaded.articleId());
        assertEquals(VerificationStatus.VERIFIED, loaded.status());
        assertEquals(rita, loaded.reviewer());
        assertEquals(rita.fullName(), loaded.reviewer().fullName());
        assertEquals(rita.username(), loaded.reviewer().username());
        assertEquals("Lock order is now consistent.", loaded.note());
        assertEquals(REVIEWED_AT, loaded.reviewedAt());
        assertStoredVerification(saved);
    }

    @Test
    void databaseErrorsAreWrappedWithoutExposingSql() throws SQLException {
        dropVerificationsTable();

        DataAccessException exception = assertThrows(
                DataAccessException.class, () -> verifications.findLatest(articleId));

        assertSafeFailure(exception);
        assertEquals("The verification could not be loaded.", exception.getMessage());
    }

    private Verification unsavedVerification(
            User reviewer, VerificationStatus status, String note, LocalDateTime reviewedAt) {
        return new Verification(0, articleId, status, reviewer, note, reviewedAt);
    }

    private void assertVerificationFields(Verification expected, Verification actual) {
        assertEquals(expected.id(), actual.id());
        assertEquals(expected.articleId(), actual.articleId());
        assertEquals(expected.status(), actual.status());
        assertEquals(expected.reviewer(), actual.reviewer());
        assertEquals(expected.note(), actual.note());
        assertEquals(expected.reviewedAt(), actual.reviewedAt());
    }

    private void assertStoredVerification(Verification expected) throws SQLException {
        String sql = """
                SELECT article_id, status, reviewer_id, note, reviewed_at
                FROM verifications WHERE id = ?
                """;
        try (PreparedStatement statement = connectionProvider.connection().prepareStatement(sql)) {
            statement.setInt(1, expected.id());
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                assertEquals(expected.articleId(), resultSet.getInt("article_id"));
                assertEquals(expected.status().name(), resultSet.getString("status"));
                assertEquals(expected.reviewer().id(), resultSet.getInt("reviewer_id"));
                assertEquals(expected.note(), resultSet.getString("note"));
                assertEquals(expected.reviewedAt().toString(), resultSet.getString("reviewed_at"));
            }
        }
    }

    private void assertSafeFailure(DataAccessException exception) {
        String message = exception.getMessage().toLowerCase();
        assertFalse(message.contains("select"));
        assertFalse(message.contains("insert"));
        assertFalse(message.contains("update"));
        assertFalse(message.contains("sqlite"));
        assertInstanceOf(SQLException.class, exception.getCause());
    }

    private void dropVerificationsTable() throws SQLException {
        try (Statement statement = connectionProvider.connection().createStatement()) {
            statement.execute("DROP TABLE verifications");
        }
    }

    private static User reviewer(String username, String email) {
        return new User(0, username + " Example", username, email, "stored-hash-" + username, Role.REVIEWER, true);
    }
}
