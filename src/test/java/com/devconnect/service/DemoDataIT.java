package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.dto.ArticleSummary;
import com.devconnect.dto.SearchCriteria;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.DuplicateException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.DatabaseInitializer;
import com.devconnect.infra.JdbcTransactionManager;
import com.devconnect.repository.sqlite.SqliteArticleRepository;
import com.devconnect.repository.sqlite.SqliteArticleVersionRepository;
import com.devconnect.repository.sqlite.SqliteCategoryRepository;
import com.devconnect.repository.sqlite.SqliteContributorRepository;
import com.devconnect.repository.sqlite.SqliteEncounterRepository;
import com.devconnect.repository.sqlite.SqliteRatingRepository;
import com.devconnect.repository.sqlite.SqliteSearchRepository;
import com.devconnect.repository.sqlite.SqliteTagRepository;
import com.devconnect.repository.sqlite.SqliteUserRepository;
import com.devconnect.repository.sqlite.SqliteVerificationRepository;
import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DemoDataIT {

    private static final String ALREADY_LOADED = "Demo data is already loaded";
    private static final Map<String, String> DEMO_PASSWORDS = demoPasswords();
    private static final LocalDate FIXED_DATE = LocalDate.of(2026, 12, 26);
    private static final Clock FIXED_CLOCK =
            Clock.fixed(FIXED_DATE.atStartOfDay(ZoneOffset.UTC).toInstant(), ZoneOffset.UTC);
    private static final String SQL_TITLE = "Nightly SQL batch deadlock on parent and child rows";
    private static final String CPP_TITLE = "C++ static library link order leaves undefined references";
    private static final String JAVA_TITLE = "Java JNI UnsatisfiedLinkError for a native library";
    private static final String GIT_TITLE = "Recover work after a Git detached HEAD checkout";

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private SqliteUserRepository users;
    private SqliteEncounterRepository encounters;
    private DemoDataService demoDataService;
    private SearchService searchService;
    private AuthService authService;
    private SessionContext session;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("demo-data-it.db"));
        new DatabaseInitializer(connectionProvider).initialize();
        users = new SqliteUserRepository(connectionProvider);
        SqliteCategoryRepository categories = new SqliteCategoryRepository(connectionProvider);
        SqliteTagRepository tags = new SqliteTagRepository(connectionProvider);
        SqliteArticleRepository articles = new SqliteArticleRepository(connectionProvider);
        SqliteArticleVersionRepository articleVersions = new SqliteArticleVersionRepository(connectionProvider);
        SqliteContributorRepository contributors = new SqliteContributorRepository(connectionProvider, Clock.systemUTC());
        SqliteVerificationRepository verifications = new SqliteVerificationRepository(connectionProvider);
        SqliteRatingRepository ratings = new SqliteRatingRepository(connectionProvider);
        encounters = new SqliteEncounterRepository(connectionProvider);
        JdbcTransactionManager transactionManager = new JdbcTransactionManager(connectionProvider);
        PasswordHasher passwordHasher = new Pbkdf2PasswordHasher();
        AccessPolicy accessPolicy = new AccessPolicy();
        ArticleService articleService = new ArticleService(
                accessPolicy,
                new ArticleValidator(categories),
                articles,
                tags,
                categories,
                articleVersions,
                verifications,
                ratings,
                encounters,
                transactionManager,
                new ArticleRevisionWriter(articles, articleVersions, contributors, transactionManager, Clock.systemUTC()), Clock.systemUTC());
        VerificationService verificationService =
                new VerificationService(accessPolicy, articles, verifications, transactionManager, Clock.systemUTC());
        RatingService ratingService = new RatingService(accessPolicy, articles, ratings, Clock.systemUTC());
        demoDataService = new DemoDataService(
                users,
                passwordHasher,
                transactionManager,
                categories,
                articleService,
                verificationService,
                ratingService,
                encounters,
                FIXED_CLOCK);
        searchService = new SearchService(accessPolicy, new SqliteSearchRepository(connectionProvider));
        session = new SessionContext();
        authService = new AuthService(users, passwordHasher, session);
    }

    @AfterEach
    void tearDown() {
        connectionProvider.close();
    }

    @Test
    void loadPersistsFourDemoUsersWithPbkdf2HashesAndAllCanSignIn() throws SQLException {
        demoDataService.load();

        assertEquals(4, userCount());
        assertStoredDemoUser("admin", Role.ADMIN);
        assertStoredDemoUser("rita", Role.REVIEWER);
        assertStoredDemoUser("alice", Role.DEVELOPER);
        assertStoredDemoUser("bob", Role.DEVELOPER);
        signInAndOut("admin");
        signInAndOut("rita");
        signInAndOut("alice");
        signInAndOut("bob");
    }

    @Test
    void repeatedLoadAgainstSqliteIsRefusedWithoutDuplicates() throws SQLException {
        demoDataService.load();

        DuplicateException refused = assertThrows(DuplicateException.class, demoDataService::load);

        assertEquals(ALREADY_LOADED, refused.getMessage());
        assertEquals(4, userCount());
    }

    @Test
    void midTransactionInsertFailureRollsBackAllDemoUsers() throws SQLException {
        createAliceInsertFailureTrigger();

        assertThrows(DataAccessException.class, demoDataService::load);

        assertEquals(0, userCount());
        assertFalse(users.existsByUsername("admin"));
        assertFalse(users.existsByUsername("rita"));
        assertFalse(users.existsByUsername("alice"));
        assertFalse(users.existsByUsername("bob"));
        assertEquals(0, tableCount("articles"));
        assertEquals(0, tableCount("ratings"));
        assertEquals(0, tableCount("encounters"));
    }

    @Test
    void loadSeedsFourArticlesWithContributorVerificationRatingsAndRelativeEncounters() throws SQLException {
        demoDataService.load();

        assertEquals(4, tableCount("articles"));
        assertEquals(1, tableCount("article_versions"));
        assertEquals(1, contributorCountForBobOnCpp());
        assertEquals(2, tableCount("verifications"));
        assertEquals(2, verifiedCountForSqlAndJava());
        assertEquals(3, tableCount("ratings"));
        assertEquals(7, tableCount("encounters"));
        List<ArticleSummary> frequent = encounters.frequentProblems();
        assertEquals(List.of(SQL_TITLE, CPP_TITLE, JAVA_TITLE), frequent.stream().map(ArticleSummary::title).toList());
        assertEquals(List.of(4, 2, 1), frequent.stream().map(ArticleSummary::encounterCount).toList());
        for (LocalDate encounteredOn : storedEncounterDates()) {
            assertFalse(encounteredOn.isBefore(FIXED_DATE.minusDays(5)));
            assertFalse(encounteredOn.isAfter(FIXED_DATE.minusDays(1)));
        }
        assertEquals(
                List.of(
                        FIXED_DATE.minusDays(5),
                        FIXED_DATE.minusDays(3),
                        FIXED_DATE.minusDays(1),
                        FIXED_DATE.minusDays(1)),
                storedEncounterDatesForTitle(SQL_TITLE));
    }

    @Test
    void gitDemoArticleIsSearchableByDetachedHeadTag() {
        demoDataService.load();
        User alice = users.findByUsername("alice").orElseThrow();

        List<ArticleSummary> results =
                searchService.search(alice, new SearchCriteria(null, null, "detached-head", null));

        assertEquals(1, results.size());
        assertEquals(GIT_TITLE, results.getFirst().title());
        assertTrue(results.getFirst().averageRating().isEmpty());
        assertEquals(0, results.getFirst().encounterCount());
    }

    @Test
    void repeatedLoadRefusesWithoutDuplicatingAnySeededTable() throws SQLException {
        demoDataService.load();

        DuplicateException refused = assertThrows(DuplicateException.class, demoDataService::load);

        assertEquals(ALREADY_LOADED, refused.getMessage());
        assertEquals(4, userCount());
        assertEquals(4, tableCount("articles"));
        assertEquals(3, tableCount("ratings"));
        assertEquals(7, tableCount("encounters"));
    }

    @Test
    void midTransactionArticleInsertFailureRollsBackUsersAndArticles() throws SQLException {
        createJavaArticleInsertFailureTrigger();

        assertThrows(DataAccessException.class, demoDataService::load);

        assertEquals(0, userCount());
        assertEquals(0, tableCount("articles"));
        assertEquals(0, tableCount("article_versions"));
        assertEquals(0, tableCount("article_contributors"));
        assertEquals(0, tableCount("verifications"));
        assertEquals(0, tableCount("ratings"));
        assertEquals(0, tableCount("encounters"));
    }

    private void assertStoredDemoUser(String username, Role role) throws SQLException {
        try (PreparedStatement statement = connectionProvider.connection().prepareStatement(
                "SELECT role, is_active, password_hash FROM users WHERE username = ?")) {
            statement.setString(1, username);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                assertEquals(role.name(), resultSet.getString("role"));
                assertEquals(1, resultSet.getInt("is_active"));
                String passwordHash = resultSet.getString("password_hash");
                assertFalse(passwordHash.isBlank());
                assertTrue(isPbkdf2Encoded(passwordHash));
                assertFalse(DEMO_PASSWORDS.containsValue(passwordHash));
            }
        }
    }

    private void signInAndOut(String username) {
        char[] password = DEMO_PASSWORDS.get(username).toCharArray();
        try {
            User signedIn = authService.login(username, password);
            assertEquals(username, signedIn.username());
            assertTrue(session.isSignedIn());
            authService.logout();
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    private void createAliceInsertFailureTrigger() throws SQLException {
        try (Statement statement = connectionProvider.connection().createStatement()) {
            statement.execute("""
                    CREATE TRIGGER fail_alice_insert
                    BEFORE INSERT ON users
                    WHEN NEW.username = 'alice'
                    BEGIN
                      SELECT RAISE(ABORT, 'forced alice insert failure');
                    END;
                    """);
        }
    }

    private void createJavaArticleInsertFailureTrigger() throws SQLException {
        try (Statement statement = connectionProvider.connection().createStatement()) {
            statement.execute("""
                    CREATE TRIGGER fail_java_article_insert
                    BEFORE INSERT ON articles
                    WHEN NEW.title = 'Java JNI UnsatisfiedLinkError for a native library'
                    BEGIN
                      SELECT RAISE(ABORT, 'forced java article insert failure');
                    END;
                    """);
        }
    }

    private int userCount() throws SQLException {
        return tableCount("users");
    }

    private int tableCount(String tableName) throws SQLException {
        try (Statement statement = connectionProvider.connection().createStatement();
                ResultSet resultSet = statement.executeQuery("SELECT COUNT(*) FROM " + tableName)) {
            assertTrue(resultSet.next());
            return resultSet.getInt(1);
        }
    }

    private int contributorCountForBobOnCpp() throws SQLException {
        try (PreparedStatement statement = connectionProvider.connection().prepareStatement(
                """
                SELECT COUNT(*)
                FROM article_contributors c
                JOIN articles a ON a.id = c.article_id
                JOIN users u ON u.id = c.user_id
                WHERE a.title = ? AND u.username = 'bob'
                """)) {
            statement.setString(1, CPP_TITLE);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getInt(1);
            }
        }
    }

    private int verifiedCountForSqlAndJava() throws SQLException {
        try (PreparedStatement statement = connectionProvider.connection().prepareStatement(
                """
                SELECT COUNT(*)
                FROM verifications v
                JOIN articles a ON a.id = v.article_id
                WHERE a.title IN (?, ?) AND v.status = 'VERIFIED'
                """)) {
            statement.setString(1, SQL_TITLE);
            statement.setString(2, JAVA_TITLE);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getInt(1);
            }
        }
    }

    private List<LocalDate> storedEncounterDates() throws SQLException {
        List<LocalDate> dates = new ArrayList<>();
        try (Statement statement = connectionProvider.connection().createStatement();
                ResultSet resultSet = statement.executeQuery(
                        "SELECT encountered_on FROM encounters ORDER BY encountered_on, id")) {
            while (resultSet.next()) {
                dates.add(LocalDate.parse(resultSet.getString("encountered_on")));
            }
        }
        return dates;
    }

    private List<LocalDate> storedEncounterDatesForTitle(String title) throws SQLException {
        List<LocalDate> dates = new ArrayList<>();
        try (PreparedStatement statement = connectionProvider.connection().prepareStatement(
                """
                SELECT e.encountered_on
                FROM encounters e
                JOIN articles a ON a.id = e.article_id
                WHERE a.title = ?
                ORDER BY e.id
                """)) {
            statement.setString(1, title);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    dates.add(LocalDate.parse(resultSet.getString("encountered_on")));
                }
            }
        }
        return dates;
    }

    private static boolean isPbkdf2Encoded(String passwordHash) {
        String[] parts = passwordHash.split(":", -1);
        return parts.length == 3 && !parts[0].isBlank() && !parts[1].isBlank() && !parts[2].isBlank();
    }

    private static Map<String, String> demoPasswords() {
        Map<String, String> passwords = new LinkedHashMap<>();
        passwords.put("admin", "admin-demo-123");
        passwords.put("rita", "rita-demo-123");
        passwords.put("alice", "alice-demo-123");
        passwords.put("bob", "bob-demo-123");
        return Map.copyOf(passwords);
    }
}
