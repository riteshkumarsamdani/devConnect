package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Category;
import com.devconnect.domain.Encounter;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.ArticleSummary;
import com.devconnect.exception.DataAccessException;
import com.devconnect.repository.EncounterRepository;
import com.devconnect.repository.memory.InMemoryCategoryRepository;
import com.devconnect.service.AccessPolicy;
import com.devconnect.service.ArticleCreationFixtures;
import com.devconnect.service.ArticleCreationFixtures.WiredArticles;
import com.devconnect.service.CategoryService;
import com.devconnect.service.EncounterService;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class FrequentProblemsFlowTest {

    private User developer;
    private User admin;
    private InMemoryCategoryRepository categories;
    private Category sql;

    @BeforeEach
    void setUp() {
        developer = ArticleCreationFixtures.user(1, "alice", Role.DEVELOPER);
        admin = ArticleCreationFixtures.user(3, "ada", Role.ADMIN);
        categories = new InMemoryCategoryRepository();
        sql = categories.save(new Category(0, "SQL"));
        categories.save(new Category(0, "Embedded"));
    }

    @Test
    void listsFrequentProblemsWithAllFiveColumnsAndBlankUnratedAverage() {
        ArticleSummary rated = new ArticleSummary(
                1, "Nightly batch deadlock", "SQL", VerificationStatus.UNVERIFIED, Optional.of(4.5), 2, 3);
        ArticleSummary unrated = new ArticleSummary(
                2, "Alpha deadlock", "SQL", VerificationStatus.UNVERIFIED, Optional.empty(), 0, 1);
        ScriptedConsoleIO console = new ScriptedConsoleIO("", "");
        FrequentProblemsFlow flow = frequentProblemsFlow(
                console, new FixedEncounterRepository(List.of(rated, unrated)));

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(FrequentProblemsFlow.HEADING));
        assertTrue(printed.contains("ID | Title                  | Technology | Encounters | Avg rating | Status"));
        assertTrue(printed.contains("1  | Nightly batch deadlock | SQL        | 3          | 4.5        | UNVERIFIED"));
        assertTrue(printed.contains("2  | Alpha deadlock         | SQL        | 1          |            | UNVERIFIED"));
        assertFalse(printed.contains("0.0"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void technologyFilterPassesSelectedCategoryId() {
        RecordingEncounterRepository encounters = new RecordingEncounterRepository();
        ScriptedConsoleIO console = new ScriptedConsoleIO(choiceFor(sql));
        FrequentProblemsFlow flow = frequentProblemsFlow(console, encounters);

        flow.run(developer);

        assertTrue(encounters.usedCategoryFilter());
        assertEquals(sql.id(), encounters.lastCategoryId());
        assertTrue(encounters.wasCalled());
    }

    @Test
    void blankTechnologySelectionPassesEmptyFilter() {
        RecordingEncounterRepository encounters = new RecordingEncounterRepository();
        ScriptedConsoleIO console = new ScriptedConsoleIO("");
        FrequentProblemsFlow flow = frequentProblemsFlow(console, encounters);

        flow.run(developer);

        assertFalse(encounters.usedCategoryFilter());
        assertNull(encounters.lastCategoryId());
        assertTrue(encounters.wasCalled());
    }

    @Test
    void emptyResultsPrintsNoEncountersLoggedWithoutTableHeader() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("");
        FrequentProblemsFlow flow = frequentProblemsFlow(console, new FixedEncounterRepository(List.of()));

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(FrequentProblemsFlow.EMPTY_MESSAGE));
        assertFalse(printed.contains(FrequentProblemsFlow.HEADING));
        assertFalse(printed.contains("ID | Title                  | Technology | Encounters | Avg rating | Status"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void invalidTechnologyChoiceRepromptsBeforeQuerying() {
        RecordingEncounterRepository encounters = new RecordingEncounterRepository();
        ScriptedConsoleIO console = new ScriptedConsoleIO("abc", "99", "1");
        FrequentProblemsFlow flow = frequentProblemsFlow(console, encounters);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(FrequentProblemsFlow.INVALID_NUMBER_MESSAGE));
        assertTrue(printed.contains(FrequentProblemsFlow.INVALID_OPTION_MESSAGE));
        assertEquals(categories.findAll().getFirst().id(), encounters.lastCategoryId());
        assertTrue(encounters.wasCalled());
    }

    @Test
    void adminPrintsAuthorPermissionMessageWithoutTableOrStackTrace() {
        WiredArticles wired = ArticleCreationFixtures.wiredArticles();
        ScriptedConsoleIO console = new ScriptedConsoleIO("");
        FrequentProblemsFlow flow =
                new FrequentProblemsFlow(
                        console,
                        wired.encounterService,
                        new CategoryService(new AccessPolicy(), wired.categories),
                        openArticleFlow(console, wired));

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Developer or reviewer permission is required."));
        assertFalse(printed.contains(FrequentProblemsFlow.HEADING));
        assertFalse(printed.contains("ID | Title                  | Technology | Encounters | Avg rating | Status"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void cancelAtTheTechnologyPromptPrintsCancelledWithoutQuerying() {
        RecordingEncounterRepository encounters = new RecordingEncounterRepository();
        ScriptedConsoleIO console = new ScriptedConsoleIO("/cancel");
        FrequentProblemsFlow flow = frequentProblemsFlow(console, encounters);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(InputCancel.FLOW_CANCEL_HINT));
        assertTrue(printed.contains(InputCancel.CANCELLED_MESSAGE));
        assertFalse(encounters.wasCalled());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void dataAccessFailurePrintsMessageWithoutStackTrace() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("");
        FrequentProblemsFlow flow = frequentProblemsFlow(console, new FailingEncounterRepository());

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Frequent problems could not be loaded."));
        assertFalse(printed.contains(FrequentProblemsFlow.HEADING));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    private FrequentProblemsFlow frequentProblemsFlow(ScriptedConsoleIO console, EncounterRepository encounters) {
        EncounterService encounterService =
                new EncounterService(
                        new AccessPolicy(),
                        ArticleCreationFixtures.wiredArticles().articles,
                        encounters,
                        Clock.systemDefaultZone());
        WiredArticles wired = ArticleCreationFixtures.wiredArticles();
        return new FrequentProblemsFlow(
                console,
                encounterService,
                new CategoryService(new AccessPolicy(), categories),
                openArticleFlow(console, wired));
    }

    private static OpenArticleFlow openArticleFlow(ScriptedConsoleIO console, WiredArticles wired) {
        return new OpenArticleFlow(
                console,
                wired.service,
                new ArticleView(),
                new EditArticleFlow(console, wired.service),
                new VersionHistoryFlow(console, wired.service),
                wired.ratingService,
                wired.encounterService);
    }

    private String choiceFor(Category category) {
        List<Category> listed = categories.findAll();
        for (int index = 0; index < listed.size(); index++) {
            if (listed.get(index).id() == category.id()) {
                return String.valueOf(index + 1);
            }
        }
        throw new AssertionError("Category was not listed: " + category.name());
    }

    private static final class FixedEncounterRepository implements EncounterRepository {

        private final List<ArticleSummary> results;

        private FixedEncounterRepository(List<ArticleSummary> results) {
            this.results = results;
        }

        @Override
        public boolean addIfAbsent(Encounter encounter) {
            throw new AssertionError("Encounters must not be written while listing frequent problems.");
        }

        @Override
        public int countFor(int articleId) {
            throw new AssertionError("Encounter counts must not be queried while listing frequent problems.");
        }

        @Override
        public List<ArticleSummary> frequentProblems() {
            return results;
        }

        @Override
        public List<ArticleSummary> frequentProblemsInCategory(int categoryId) {
            return results;
        }
    }

    private static final class RecordingEncounterRepository implements EncounterRepository {

        private boolean called;
        private boolean usedCategoryFilter;
        private Integer lastCategoryId;

        @Override
        public boolean addIfAbsent(Encounter encounter) {
            throw new AssertionError("Encounters must not be written while listing frequent problems.");
        }

        @Override
        public int countFor(int articleId) {
            throw new AssertionError("Encounter counts must not be queried while listing frequent problems.");
        }

        @Override
        public List<ArticleSummary> frequentProblems() {
            called = true;
            usedCategoryFilter = false;
            lastCategoryId = null;
            return List.of();
        }

        @Override
        public List<ArticleSummary> frequentProblemsInCategory(int categoryId) {
            called = true;
            usedCategoryFilter = true;
            lastCategoryId = categoryId;
            return List.of();
        }

        private boolean wasCalled() {
            return called;
        }

        private boolean usedCategoryFilter() {
            return usedCategoryFilter;
        }

        private Integer lastCategoryId() {
            return lastCategoryId;
        }
    }

    private static final class FailingEncounterRepository implements EncounterRepository {

        @Override
        public boolean addIfAbsent(Encounter encounter) {
            throw new DataAccessException("Frequent problems could not be loaded.");
        }

        @Override
        public int countFor(int articleId) {
            throw new DataAccessException("Frequent problems could not be loaded.");
        }

        @Override
        public List<ArticleSummary> frequentProblems() {
            throw new DataAccessException("Frequent problems could not be loaded.");
        }

        @Override
        public List<ArticleSummary> frequentProblemsInCategory(int categoryId) {
            throw new DataAccessException("Frequent problems could not be loaded.");
        }
    }
}
