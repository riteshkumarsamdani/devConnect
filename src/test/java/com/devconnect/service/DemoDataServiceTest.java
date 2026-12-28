package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.Category;
import com.devconnect.domain.Encounter;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.ArticleSummary;
import com.devconnect.exception.DuplicateException;
import com.devconnect.repository.EncounterRepository;
import com.devconnect.repository.memory.ImmediateTransactionManager;
import com.devconnect.repository.memory.InMemoryArticleRepository;
import com.devconnect.repository.memory.InMemoryArticleVersionRepository;
import com.devconnect.repository.memory.InMemoryCategoryRepository;
import com.devconnect.repository.memory.InMemoryContributorRepository;
import com.devconnect.repository.memory.InMemoryEncounterRepository;
import com.devconnect.repository.memory.InMemoryRatingRepository;
import com.devconnect.repository.memory.InMemoryStore;
import com.devconnect.repository.memory.InMemoryTagRepository;
import com.devconnect.repository.memory.InMemoryUserRepository;
import com.devconnect.repository.memory.InMemoryVerificationRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DemoDataServiceTest {

    private static final String ENCODED_HASH = "encoded-hash-value";
    private static final String ALREADY_LOADED = "Demo data is already loaded";
    private static final LocalDate FIXED_DATE = LocalDate.of(2026, 12, 26);
    private static final Clock FIXED_CLOCK =
            Clock.fixed(FIXED_DATE.atStartOfDay(ZoneOffset.UTC).toInstant(), ZoneOffset.UTC);
    private static final List<String> DEMO_CATEGORY_NAMES = List.of("SQL", "C++", "Java", "Git");
    private static final String SQL_TITLE = "Nightly SQL batch deadlock on parent and child rows";
    private static final String CPP_TITLE = "C++ static library link order leaves undefined references";
    private static final String JAVA_TITLE = "Java JNI UnsatisfiedLinkError for a native library";
    private static final String GIT_TITLE = "Recover work after a Git detached HEAD checkout";

    private InMemoryUserRepository users;
    private InMemoryArticleRepository articles;
    private InMemoryArticleVersionRepository articleVersions;
    private InMemoryRatingRepository ratings;
    private RecordingEncounterRepository encounters;
    private DemoDataService demoDataService;

    @BeforeEach
    void setUp() {
        WiredDemo wired = wiredDemo(new StubPasswordHasher());
        users = wired.users;
        articles = wired.articles;
        articleVersions = wired.articleVersions;
        ratings = wired.ratings;
        encounters = wired.encounters;
        demoDataService = wired.demoDataService;
    }

    @Test
    void loadCreatesAllFourDemoUsersWithExpectedRolesAndActiveStatus() {
        List<String> loaded = demoDataService.load();

        assertEquals(List.of("admin", "rita", "alice", "bob"), loaded);
        assertEquals(4, users.findAll().size());
        assertDemoUser("admin", Role.ADMIN);
        assertDemoUser("rita", Role.REVIEWER);
        assertDemoUser("alice", Role.DEVELOPER);
        assertDemoUser("bob", Role.DEVELOPER);
    }

    @Test
    void loadStoresHashedPasswordsAndClearsInputCharArray() {
        RecordingPasswordHasher hasher = new RecordingPasswordHasher();
        WiredDemo wired = wiredDemo(hasher);
        users = wired.users;
        demoDataService = wired.demoDataService;

        demoDataService.load();

        assertEquals(4, hasher.capturedPasswords().size());
        for (char[] captured : hasher.capturedPasswords()) {
            for (char character : captured) {
                assertEquals('\0', character);
            }
        }
        for (User user : users.findAll()) {
            assertFalse(user.passwordHash().isBlank());
            assertEquals(ENCODED_HASH, user.passwordHash());
            assertFalse(user.passwordHash().contains("demo-123"));
        }
    }

    @Test
    void repeatedLoadIsRefusedWithAlreadyLoadedMessageAndCreatesNoDuplicates() {
        demoDataService.load();

        DuplicateException refused = assertThrows(DuplicateException.class, demoDataService::load);

        assertEquals(ALREADY_LOADED, refused.getMessage());
        assertEquals(4, users.findAll().size());
    }

    @Test
    void partialPreExistingDemoUsernameRefusesLoadWithoutAddingOthers() {
        users.save(new User(0, "Rita Reviewer", "rita", "rita@devconnect.local", ENCODED_HASH, Role.REVIEWER, true));

        DuplicateException refused = assertThrows(DuplicateException.class, demoDataService::load);

        assertEquals(ALREADY_LOADED, refused.getMessage());
        assertEquals(1, users.findAll().size());
        assertTrue(users.existsByUsername("rita"));
        assertFalse(users.existsByUsername("admin"));
        assertFalse(users.existsByUsername("alice"));
        assertFalse(users.existsByUsername("bob"));
    }

    @Test
    void unrelatedExistingUserDoesNotBlockDemoSeed() {
        users.save(new User(0, "Cara Dev", "cara", "cara@devconnect.local", ENCODED_HASH, Role.DEVELOPER, true));

        List<String> loaded = demoDataService.load();

        assertEquals(List.of("admin", "rita", "alice", "bob"), loaded);
        assertEquals(5, users.findAll().size());
        assertTrue(users.existsByUsername("cara"));
    }

    @Test
    void loadCreatesFourSampleArticlesWithExpectedStatusesVersionsAndContributors() {
        demoDataService.load();

        assertEquals(4, articles.findAll().size());
        Article sql = articleNamed(SQL_TITLE);
        Article cpp = articleNamed(CPP_TITLE);
        Article java = articleNamed(JAVA_TITLE);
        Article git = articleNamed(GIT_TITLE);
        assertEquals(VerificationStatus.VERIFIED, sql.status());
        assertEquals(1, sql.currentVersion());
        assertEquals(VerificationStatus.UNVERIFIED, cpp.status());
        assertEquals(2, cpp.currentVersion());
        assertTrue(cpp.contributors().stream().anyMatch(user -> "bob".equals(user.username())));
        assertTrue(articleVersions.find(cpp.id(), 1).isPresent());
        assertEquals(VerificationStatus.VERIFIED, java.status());
        assertEquals(1, java.currentVersion());
        assertEquals(VerificationStatus.UNVERIFIED, git.status());
        assertEquals(1, git.currentVersion());
    }

    @Test
    void loadPopulatesFrequentProblemsAndRelativeEncounterDates() {
        demoDataService.load();

        List<ArticleSummary> frequent = encounters.frequentProblems();
        assertEquals(List.of(SQL_TITLE, CPP_TITLE, JAVA_TITLE), frequent.stream().map(ArticleSummary::title).toList());
        assertEquals(List.of(4, 2, 1), frequent.stream().map(ArticleSummary::encounterCount).toList());
        assertTrue(frequent.stream().noneMatch(row -> GIT_TITLE.equals(row.title())));
        assertEquals(7, encounters.recorded().size());
        for (Encounter encounter : encounters.recorded()) {
            assertFalse(encounter.encounteredOn().isBefore(FIXED_DATE.minusDays(5)));
            assertFalse(encounter.encounteredOn().isAfter(FIXED_DATE.minusDays(1)));
        }
        assertEncounterDate(SQL_TITLE, "alice", 5);
        assertEncounterDate(SQL_TITLE, "bob", 3);
        assertEncounterDate(SQL_TITLE, "rita", 1);
        assertEncounterDate(SQL_TITLE, "bob", 1);
        assertEncounterDate(CPP_TITLE, "bob", 2);
        assertEncounterDate(CPP_TITLE, "alice", 4);
        assertEncounterDate(JAVA_TITLE, "alice", 3);
    }

    @Test
    void loadPopulatesRatingsWithFourPointFiveAverageOnJavaArticle() {
        demoDataService.load();

        assertEquals(4.5, ratings.summaryFor(articleNamed(JAVA_TITLE).id()).averageScore().orElseThrow());
        assertEquals(2, ratings.summaryFor(articleNamed(JAVA_TITLE).id()).ratingCount());
        assertEquals(5.0, ratings.summaryFor(articleNamed(SQL_TITLE).id()).averageScore().orElseThrow());
        assertEquals(1, ratings.summaryFor(articleNamed(SQL_TITLE).id()).ratingCount());
        assertEquals(0, ratings.summaryFor(articleNamed(CPP_TITLE).id()).ratingCount());
        assertEquals(0, ratings.summaryFor(articleNamed(GIT_TITLE).id()).ratingCount());
    }

    @Test
    void repeatedLoadRefusesAndDoesNotDuplicateArticlesRatingsOrEncounters() {
        demoDataService.load();

        DuplicateException refused = assertThrows(DuplicateException.class, demoDataService::load);

        assertEquals(ALREADY_LOADED, refused.getMessage());
        assertEquals(4, users.findAll().size());
        assertEquals(4, articles.findAll().size());
        assertEquals(3, ratingCount());
        assertEquals(7, encounters.recorded().size());
    }

    @Test
    void fixtureTextContainsNoSecretsOrCompanyData() {
        List<String> forbidden = List.of(
                "password=", "token", "secret", "key=", "demo-123", "in time tec", "magicfx", "robomq");

        for (String value : DemoArticles.allTextValues()) {
            String normalized = value.toLowerCase(Locale.ROOT);
            for (String fragment : forbidden) {
                assertFalse(normalized.contains(fragment), value);
            }
        }
    }

    private void assertDemoUser(String username, Role role) {
        User user = users.findByUsername(username).orElseThrow();
        assertEquals(role, user.role());
        assertTrue(user.active());
    }

    private Article articleNamed(String title) {
        return articles.findAll().stream()
                .filter(item -> title.equals(item.title()))
                .findFirst()
                .flatMap(item -> articles.findById(item.id()))
                .orElseThrow();
    }

    private void assertEncounterDate(String title, String username, int daysAgo) {
        int articleId = articleNamed(title).id();
        assertTrue(encounters.recorded().stream()
                .anyMatch(encounter -> encounter.articleId() == articleId
                        && username.equals(encounter.user().username())
                        && FIXED_DATE.minusDays(daysAgo).equals(encounter.encounteredOn())));
    }

    private int ratingCount() {
        int total = 0;
        for (var item : articles.findAll()) {
            total += ratings.summaryFor(item.id()).ratingCount();
        }
        return total;
    }

    private static WiredDemo wiredDemo(PasswordHasher passwordHasher) {
        InMemoryStore store = new InMemoryStore();
        InMemoryUserRepository users = new InMemoryUserRepository(store);
        InMemoryCategoryRepository categories = new InMemoryCategoryRepository(store);
        seedDemoCategories(categories);
        InMemoryTagRepository tags = new InMemoryTagRepository(store);
        InMemoryArticleRepository articles = new InMemoryArticleRepository(store);
        InMemoryArticleVersionRepository articleVersions = new InMemoryArticleVersionRepository(store);
        InMemoryContributorRepository contributors = new InMemoryContributorRepository(store);
        InMemoryVerificationRepository verifications = new InMemoryVerificationRepository(store);
        InMemoryRatingRepository ratings = new InMemoryRatingRepository(store);
        RecordingEncounterRepository encounters =
                new RecordingEncounterRepository(new InMemoryEncounterRepository(store));
        ImmediateTransactionManager transactions = new ImmediateTransactionManager();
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
                transactions,
                new ArticleRevisionWriter(articles, articleVersions, contributors, transactions, Clock.systemUTC()), Clock.systemUTC());
        VerificationService verificationService =
                new VerificationService(accessPolicy, articles, verifications, transactions, Clock.systemUTC());
        RatingService ratingService = new RatingService(accessPolicy, articles, ratings, Clock.systemUTC());
        DemoDataService demoDataService = new DemoDataService(
                users,
                passwordHasher,
                transactions,
                categories,
                articleService,
                verificationService,
                ratingService,
                encounters,
                FIXED_CLOCK);
        return new WiredDemo(users, articles, articleVersions, ratings, encounters, demoDataService);
    }

    private static void seedDemoCategories(InMemoryCategoryRepository categories) {
        for (String name : DEMO_CATEGORY_NAMES) {
            categories.save(new Category(0, name));
        }
    }

    private record WiredDemo(
            InMemoryUserRepository users,
            InMemoryArticleRepository articles,
            InMemoryArticleVersionRepository articleVersions,
            InMemoryRatingRepository ratings,
            RecordingEncounterRepository encounters,
            DemoDataService demoDataService) {
    }

    private static final class RecordingEncounterRepository implements EncounterRepository {

        private final InMemoryEncounterRepository delegate;
        private final List<Encounter> recorded = new ArrayList<>();

        private RecordingEncounterRepository(InMemoryEncounterRepository delegate) {
            this.delegate = delegate;
        }

        @Override
        public boolean addIfAbsent(Encounter encounter) {
            boolean added = delegate.addIfAbsent(encounter);
            if (added) {
                recorded.add(encounter);
            }
            return added;
        }

        @Override
        public int countFor(int articleId) {
            return delegate.countFor(articleId);
        }

        @Override
        public List<ArticleSummary> frequentProblems() {
            return delegate.frequentProblems();
        }

        @Override
        public List<ArticleSummary> frequentProblemsInCategory(int categoryId) {
            return delegate.frequentProblemsInCategory(categoryId);
        }

        private List<Encounter> recorded() {
            return List.copyOf(recorded);
        }
    }

    private static final class StubPasswordHasher implements PasswordHasher {

        @Override
        public String hash(char[] password) {
            return ENCODED_HASH;
        }

        @Override
        public boolean matches(char[] password, String encodedHash) {
            return ENCODED_HASH.equals(encodedHash);
        }
    }

    private static final class RecordingPasswordHasher implements PasswordHasher {

        private final List<char[]> capturedPasswords = new ArrayList<>();

        @Override
        public String hash(char[] password) {
            capturedPasswords.add(password);
            return ENCODED_HASH;
        }

        @Override
        public boolean matches(char[] password, String encodedHash) {
            return ENCODED_HASH.equals(encodedHash);
        }

        private List<char[]> capturedPasswords() {
            return capturedPasswords;
        }
    }
}
