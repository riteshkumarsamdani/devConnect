package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.Category;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.ArticleDraft;
import com.devconnect.dto.KnowledgeBaseSummary;
import com.devconnect.dto.KnowledgeBaseSummary.CategoryCount;
import com.devconnect.dto.KnowledgeBaseSummary.TopEncounteredArticle;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.ReportRepository;
import com.devconnect.repository.memory.ImmediateTransactionManager;
import com.devconnect.repository.memory.InMemoryArticleRepository;
import com.devconnect.repository.memory.InMemoryArticleVersionRepository;
import com.devconnect.repository.memory.InMemoryCategoryRepository;
import com.devconnect.repository.memory.InMemoryContributorRepository;
import com.devconnect.repository.memory.InMemoryEncounterRepository;
import com.devconnect.repository.memory.InMemoryRatingRepository;
import com.devconnect.repository.memory.InMemoryReportRepository;
import com.devconnect.repository.memory.InMemoryStore;
import com.devconnect.repository.memory.InMemoryTagRepository;
import com.devconnect.repository.memory.InMemoryVerificationRepository;
import java.time.Clock;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ReportServiceTest {

    private ReportFixture fixture;
    private User reviewer;
    private User admin;
    private User developer;

    @BeforeEach
    void setUp() {
        fixture = new ReportFixture();
        reviewer = ArticleCreationFixtures.user(2, "rita", Role.REVIEWER);
        admin = ArticleCreationFixtures.user(3, "ada", Role.ADMIN);
        developer = ArticleCreationFixtures.user(1, "alice", Role.DEVELOPER);
    }

    @Test
    void reviewerReceivesAccurateCountsAndTopFiveEncounteredArticles() {
        seedSevenArticlesWithSixEncountered();

        KnowledgeBaseSummary summary = fixture.reportService.knowledgeBaseSummary(reviewer);

        assertEquals(7, summary.totalArticles());
        assertEquals(2, summary.verifiedCount());
        assertEquals(5, summary.unverifiedCount());
        assertEquals(
                List.of(
                        new CategoryCount("Git", 0),
                        new CategoryCount("Java", 1),
                        new CategoryCount("SQL", 6)),
                summary.countsByCategory());
        assertEquals(
                List.of(
                        "Nightly batch deadlock",
                        "Alpha leak",
                        "beta timeout",
                        "Cache stampede",
                        "Connection pool exhausted"),
                summary.topEncountered().stream().map(TopEncounteredArticle::title).toList());
        assertEquals(5, summary.topEncountered().size());
        assertTrue(summary.topEncountered().stream().noneMatch(row -> "Java leak".equals(row.title())));
        assertTrue(summary.topEncountered().stream().noneMatch(row -> "Unused article".equals(row.title())));
    }

    @Test
    void adminReceivesKnowledgeBaseSummary() {
        fixture.categories.save(new Category(0, "SQL"));
        Article saved = createNamed(developer, fixture.sqlId(), "Nightly batch deadlock");
        logEncounters(saved, 1);

        KnowledgeBaseSummary summary = fixture.reportService.knowledgeBaseSummary(admin);

        assertEquals(1, summary.totalArticles());
        assertEquals(0, summary.verifiedCount());
        assertEquals(1, summary.unverifiedCount());
        assertEquals(List.of(new CategoryCount("SQL", 1)), summary.countsByCategory());
        assertEquals(1, summary.topEncountered().size());
        assertEquals(saved.id(), summary.topEncountered().getFirst().id());
    }

    @Test
    void serviceRequestsLimitOfFiveFromRepository() {
        RecordingReportRepository reports = new RecordingReportRepository();
        ReportService service = new ReportService(new AccessPolicy(), reports);

        service.knowledgeBaseSummary(reviewer);

        assertEquals(5, reports.lastTopLimit());
        assertEquals(1, reports.callCount());
    }

    @Test
    void emptyDatabaseReturnsZerosAndEmptyTopList() {
        fixture.categories.save(new Category(0, "SQL"));
        fixture.categories.save(new Category(0, "Java"));

        KnowledgeBaseSummary summary = fixture.reportService.knowledgeBaseSummary(reviewer);

        assertEquals(0, summary.totalArticles());
        assertEquals(0, summary.verifiedCount());
        assertEquals(0, summary.unverifiedCount());
        assertEquals(List.of(new CategoryCount("Java", 0), new CategoryCount("SQL", 0)), summary.countsByCategory());
        assertEquals(List.of(), summary.topEncountered());
    }

    @Test
    void developerIsRefusedBeforeAnyRepositoryCall() {
        RejectingReportRepository reports = new RejectingReportRepository();
        ReportService service = new ReportService(new AccessPolicy(), reports);

        AuthorizationException exception = assertThrows(
                AuthorizationException.class, () -> service.knowledgeBaseSummary(developer));

        assertEquals(AccessPolicy.REVIEWER_OR_ADMIN_PERMISSION_REQUIRED, exception.getMessage());
        assertEquals(0, reports.callCount());
    }

    @Test
    void nullActorIsRefusedBeforeAnyRepositoryCall() {
        RejectingReportRepository reports = new RejectingReportRepository();
        ReportService service = new ReportService(new AccessPolicy(), reports);

        ValidationException exception =
                assertThrows(ValidationException.class, () -> service.knowledgeBaseSummary(null));

        assertEquals(AccessPolicy.USER_REQUIRED, exception.getMessage());
        assertEquals(0, reports.callCount());
    }

    @Test
    void tieInEncounterCountOrdersByTitleCaseInsensitively() {
        fixture.categories.save(new Category(0, "SQL"));
        Article beta = createNamed(developer, fixture.sqlId(), "beta leak");
        Article alpha = createNamed(developer, fixture.sqlId(), "Alpha leak");
        logEncounters(beta, 1);
        logEncounters(alpha, 1);

        KnowledgeBaseSummary summary = fixture.reportService.knowledgeBaseSummary(reviewer);

        assertEquals(
                List.of("Alpha leak", "beta leak"),
                summary.topEncountered().stream().map(TopEncounteredArticle::title).toList());
    }

    private void seedSevenArticlesWithSixEncountered() {
        fixture.categories.save(new Category(0, "SQL"));
        fixture.categories.save(new Category(0, "Java"));
        fixture.categories.save(new Category(0, "Git"));
        Article nightly = createNamed(developer, fixture.sqlId(), "Nightly batch deadlock");
        Article alpha = createNamed(developer, fixture.sqlId(), "Alpha leak");
        Article beta = createNamed(developer, fixture.sqlId(), "beta timeout");
        Article cache = createNamed(developer, fixture.sqlId(), "Cache stampede");
        Article pool = createNamed(developer, fixture.sqlId(), "Connection pool exhausted");
        Article javaLeak = createNamed(developer, fixture.javaId(), "Java leak");
        createNamed(developer, fixture.sqlId(), "Unused article");
        fixture.verificationService.setStatus(reviewer, nightly.id(), VerificationStatus.VERIFIED, "Checked");
        fixture.verificationService.setStatus(reviewer, alpha.id(), VerificationStatus.VERIFIED, "Checked");
        logEncounters(nightly, 3);
        logEncounters(alpha, 2);
        logEncounters(beta, 2);
        logEncounters(cache, 1);
        logEncounters(pool, 1);
        logEncounters(javaLeak, 1);
    }

    private Article createNamed(User author, int categoryId, String title) {
        ArticleDraft draft = ArticleCreationFixtures.completeDraft(categoryId);
        return fixture.articleService.createArticle(
                author,
                new ArticleDraft(
                        title,
                        draft.categoryId(),
                        draft.problemDescription(),
                        draft.environment(),
                        draft.rootCause(),
                        draft.troubleshootingSteps(),
                        draft.tags(),
                        draft.solutions()));
    }

    private void logEncounters(Article article, int count) {
        List<User> actors = List.of(
                developer,
                reviewer,
                ArticleCreationFixtures.user(4, "bob", Role.DEVELOPER));
        for (int index = 0; index < count; index++) {
            fixture.encounterService.logEncounter(article.id(), actors.get(index));
        }
    }

    private static final class ReportFixture {

        private final InMemoryStore store = new InMemoryStore();
        private final InMemoryCategoryRepository categories = new InMemoryCategoryRepository(store);
        private final InMemoryArticleRepository articles = new InMemoryArticleRepository(store);
        private final InMemoryEncounterRepository encounters = new InMemoryEncounterRepository(store);
        private final ArticleService articleService;
        private final EncounterService encounterService;
        private final VerificationService verificationService;
        private final ReportService reportService;

        private ReportFixture() {
            InMemoryTagRepository tags = new InMemoryTagRepository(store);
            InMemoryArticleVersionRepository articleVersions = new InMemoryArticleVersionRepository(store);
            InMemoryContributorRepository contributors = new InMemoryContributorRepository(store);
            InMemoryVerificationRepository verifications = new InMemoryVerificationRepository(store);
            InMemoryRatingRepository ratings = new InMemoryRatingRepository(store);
            ImmediateTransactionManager transactions = new ImmediateTransactionManager();
            AccessPolicy accessPolicy = new AccessPolicy();
            this.articleService = new ArticleService(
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
            this.encounterService = new EncounterService(accessPolicy, articles, encounters, Clock.systemUTC());
            this.verificationService =
                    new VerificationService(accessPolicy, articles, verifications, transactions, Clock.systemUTC());
            this.reportService = new ReportService(accessPolicy, new InMemoryReportRepository(store));
        }

        private int sqlId() {
            return categories.findByName("SQL").orElseThrow().id();
        }

        private int javaId() {
            return categories.findByName("Java").orElseThrow().id();
        }
    }

    private static final class RecordingReportRepository implements ReportRepository {

        private int callCount;
        private int lastTopLimit;

        @Override
        public KnowledgeBaseSummary summarize(int topLimit) {
            callCount++;
            lastTopLimit = topLimit;
            return new KnowledgeBaseSummary(0, 0, 0, List.of(), List.of());
        }

        private int callCount() {
            return callCount;
        }

        private int lastTopLimit() {
            return lastTopLimit;
        }
    }

    private static final class RejectingReportRepository implements ReportRepository {

        private int callCount;

        @Override
        public KnowledgeBaseSummary summarize(int topLimit) {
            callCount++;
            throw new AssertionError("Report repository must not be called before authorization.");
        }

        private int callCount() {
            return callCount;
        }
    }
}
