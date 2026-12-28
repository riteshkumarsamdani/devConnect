package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.Encounter;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.ArticleSummary;
import com.devconnect.exception.DataAccessException;
import com.devconnect.repository.EncounterRepository;
import com.devconnect.service.AccessPolicy;
import com.devconnect.service.ArticleCreationFixtures;
import com.devconnect.service.ArticleCreationFixtures.WiredArticles;
import com.devconnect.service.EncounterService;
import java.time.Clock;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OpenArticleFlowTest {

    private static final String EDIT_OPTION = "1";
    private static final String VERSION_HISTORY_OPTION = "2";
    private static final String RATE_OPTION = "3";
    private static final String ENCOUNTER_OPTION = "4";
    private static final String BACK_OPTION = "5";
    private static final String GO_BACK_FROM_HISTORY = "0";
    private static final String EDIT_TEXT_OPTION = "1";
    private static final String EDIT_BACK_OPTION = "6";

    private WiredArticles wired;
    private User developer;
    private User bob;

    @BeforeEach
    void setUp() {
        wired = ArticleCreationFixtures.wiredArticles();
        developer = ArticleCreationFixtures.user(1, "alice", Role.DEVELOPER);
        bob = ArticleCreationFixtures.user(4, "bob", Role.DEVELOPER);
    }

    @Test
    void existingIdPrintsTheArticleAndReturnsOnBack() {
        Article saved = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO(String.valueOf(saved.id()), BACK_OPTION);
        OpenArticleFlow flow = openArticleFlow(console);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Article #" + saved.id() + ": " + saved.title()));
        assertTrue(printed.contains("Article actions"));
        assertTrue(printed.contains("1. Edit article"));
        assertTrue(printed.contains("2. Version history"));
        assertTrue(printed.contains("3. Rate article"));
        assertTrue(printed.contains("4. I encountered this"));
        assertTrue(printed.contains("5. Back"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void missingIdPrintsNotFoundAndReturnsWithoutAStackTrace() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("999");
        OpenArticleFlow flow = openArticleFlow(console);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Article 999 was not found."));
        assertFalse(printed.contains("Article actions"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void nonNumericIdIsRepromptedThenTheValidIdOpens() {
        Article saved = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO("abc", String.valueOf(saved.id()), BACK_OPTION);
        OpenArticleFlow flow = openArticleFlow(console);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Please enter a number."));
        assertTrue(printed.contains("Article #" + saved.id() + ": " + saved.title()));
        assertTrue(printed.contains("Article actions"));
    }

    @Test
    void outOfRangeActionRedisplaysTheActionMenuBeforeBack() {
        Article saved = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO(String.valueOf(saved.id()), "9", BACK_OPTION);
        OpenArticleFlow flow = openArticleFlow(console);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Invalid option"));
        assertEquals(2, countOccurrences(printed, "Article actions"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void readingAnUnverifiedArticleLeavesTheStoredStatusUnverified() {
        Article saved = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO(String.valueOf(saved.id()), BACK_OPTION);
        OpenArticleFlow flow = openArticleFlow(console);

        flow.run(developer);

        assertEquals(
                VerificationStatus.UNVERIFIED, wired.articles.findById(saved.id()).orElseThrow().status());
    }

    @Test
    void selectingEditArticleSavesVersionTwoAndRefreshesTheRenderedArticle() {
        Article saved = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                String.valueOf(saved.id()),
                EDIT_OPTION,
                EDIT_TEXT_OPTION,
                "Updated deadlock title",
                "",
                "",
                "",
                "",
                "Clarified the title",
                EDIT_BACK_OPTION,
                BACK_OPTION);
        OpenArticleFlow flow = openArticleFlow(console);

        flow.run(developer);

        Article updated = wired.articles.findById(saved.id()).orElseThrow();
        String printed = console.capturedOutput();
        assertEquals(2, updated.currentVersion());
        assertEquals("Updated deadlock title", updated.title());
        assertTrue(printed.contains("Article updated. Version: 2"));
        assertTrue(printed.contains("Article #" + saved.id() + ": Updated deadlock title"));
        assertTrue(printed.contains("Version: 2"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void selectingVersionHistoryThenGoingBackReturnsToArticleActions() {
        Article saved = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                String.valueOf(saved.id()),
                VERSION_HISTORY_OPTION,
                GO_BACK_FROM_HISTORY,
                BACK_OPTION);
        OpenArticleFlow flow = openArticleFlow(console);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(VersionHistoryFlow.HEADING));
        assertEquals(2, countOccurrences(printed, "Article actions"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void rateActionSavesRatingPrintsSummaryAndRerendersArticleView() {
        Article saved = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                String.valueOf(saved.id()), RATE_OPTION, "4", BACK_OPTION);
        OpenArticleFlow flow = openArticleFlow(console);

        flow.run(bob);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Rating saved: 4.0 (1 rating)"));
        assertTrue(printed.contains("Rating: 4.0 (1 rating)"));
        assertEquals(1, wired.ratings.summaryFor(saved.id()).ratingCount());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void reRatingUpdatesExistingRatingAndRerendersNewAverage() {
        Article saved = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                String.valueOf(saved.id()), RATE_OPTION, "4", RATE_OPTION, "2", BACK_OPTION);
        OpenArticleFlow flow = openArticleFlow(console);

        flow.run(bob);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Rating saved: 2.0 (1 rating)"));
        assertTrue(printed.contains("Rating: 2.0 (1 rating)"));
        assertEquals(1, wired.ratings.summaryFor(saved.id()).ratingCount());
        assertEquals(2.0, wired.ratings.summaryFor(saved.id()).averageScore().orElseThrow());
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void authorSelfRatingPrintsRefusalWithoutStackTrace() {
        Article saved = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                String.valueOf(saved.id()), RATE_OPTION, "4", BACK_OPTION);
        OpenArticleFlow flow = openArticleFlow(console);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("You cannot rate your own article"));
        assertEquals(0, wired.ratings.summaryFor(saved.id()).ratingCount());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void nonNumericScorePrintsExactRangeMessageWithoutStackTrace() {
        Article saved = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                String.valueOf(saved.id()), RATE_OPTION, "abc", BACK_OPTION);
        OpenArticleFlow flow = openArticleFlow(console);

        flow.run(bob);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Score must be a whole number from 1 to 5"));
        assertEquals(0, wired.ratings.summaryFor(saved.id()).ratingCount());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
        assertFalse(printed.contains("Please enter a number."));
    }

    @Test
    void outOfRangeScorePrintsExactRangeMessageWithoutStackTrace() {
        Article saved = createArticle();
        ScriptedConsoleIO zeroConsole = new ScriptedConsoleIO(
                String.valueOf(saved.id()), RATE_OPTION, "0", BACK_OPTION);
        ScriptedConsoleIO sixConsole = new ScriptedConsoleIO(
                String.valueOf(saved.id()), RATE_OPTION, "6", BACK_OPTION);

        openArticleFlow(zeroConsole).run(bob);
        openArticleFlow(sixConsole).run(bob);

        String zeroPrinted = zeroConsole.capturedOutput();
        String sixPrinted = sixConsole.capturedOutput();
        assertTrue(zeroPrinted.contains("Score must be a whole number from 1 to 5"));
        assertTrue(sixPrinted.contains("Score must be a whole number from 1 to 5"));
        assertEquals(0, wired.ratings.summaryFor(saved.id()).ratingCount());
        assertFalse(zeroPrinted.contains("Exception"));
        assertFalse(sixPrinted.contains("Exception"));
        assertFalse(zeroPrinted.contains("at com.devconnect"));
        assertFalse(sixPrinted.contains("at com.devconnect"));
    }

    @Test
    void encounterActionLogsFirstEncounterAndRerendersIncrementedCount() {
        Article saved = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                String.valueOf(saved.id()), ENCOUNTER_OPTION, BACK_OPTION);
        OpenArticleFlow flow = openArticleFlow(console);

        flow.run(bob);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Encounter logged for today."));
        assertTrue(printed.contains("Encounters: 1"));
        assertEquals(1, wired.encounters.countFor(saved.id()));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void duplicateEncounterSameDayPrintsAlreadyLoggedTodayWithoutReIncrementing() {
        Article saved = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                String.valueOf(saved.id()), ENCOUNTER_OPTION, ENCOUNTER_OPTION, BACK_OPTION);
        OpenArticleFlow flow = openArticleFlow(console);

        flow.run(bob);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Encounter logged for today."));
        assertTrue(printed.contains("Already logged today"));
        assertEquals(1, wired.encounters.countFor(saved.id()));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void authorCanLogEncounterFromOpenArticleFlow() {
        Article saved = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                String.valueOf(saved.id()), ENCOUNTER_OPTION, BACK_OPTION);
        OpenArticleFlow flow = openArticleFlow(console);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Encounter logged for today."));
        assertTrue(printed.contains("Encounters: 1"));
        assertEquals(1, wired.encounters.countFor(saved.id()));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void blankArticleIdReturnsWithoutOpeningAnArticle() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("");
        OpenArticleFlow flow = openArticleFlow(console);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(InputCancel.FLOW_CANCEL_HINT));
        assertFalse(printed.contains("Article actions"));
        assertFalse(printed.contains(InputCancel.CANCELLED_MESSAGE));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void cancelAtTheArticleIdPromptPrintsCancelled() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("/back");
        OpenArticleFlow flow = openArticleFlow(console);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(InputCancel.CANCELLED_MESSAGE));
        assertFalse(printed.contains("Article actions"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void cancelAtTheRatingScorePromptPrintsCancelledAndSavesNothing() {
        Article saved = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                String.valueOf(saved.id()), RATE_OPTION, "/cancel", BACK_OPTION);
        OpenArticleFlow flow = openArticleFlow(console);

        flow.run(bob);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(InputCancel.CANCELLED_MESSAGE));
        assertEquals(0, wired.ratings.summaryFor(saved.id()).ratingCount());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void encounterFailurePrintsMessageWithoutStackTrace() {
        Article saved = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                String.valueOf(saved.id()), ENCOUNTER_OPTION, BACK_OPTION);
        OpenArticleFlow flow = new OpenArticleFlow(
                console,
                wired.service,
                new ArticleView(),
                new EditArticleFlow(console, wired.service),
                new VersionHistoryFlow(console, wired.service),
                wired.ratingService,
                new EncounterService(
                        new AccessPolicy(),
                        wired.articles,
                        new FailingEncounterRepository(),
                        Clock.systemDefaultZone()));

        flow.run(bob);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("The encounter could not be saved."));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    private Article createArticle() {
        return wired.service.createArticle(developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));
    }

    private OpenArticleFlow openArticleFlow(ScriptedConsoleIO console) {
        return new OpenArticleFlow(
                console,
                wired.service,
                new ArticleView(),
                new EditArticleFlow(console, wired.service),
                new VersionHistoryFlow(console, wired.service),
                wired.ratingService,
                wired.encounterService);
    }

    private static int countOccurrences(String text, String fragment) {
        int count = 0;
        int index = 0;
        while ((index = text.indexOf(fragment, index)) >= 0) {
            count++;
            index += fragment.length();
        }
        return count;
    }

    private static final class FailingEncounterRepository implements EncounterRepository {

        @Override
        public boolean addIfAbsent(Encounter encounter) {
            throw new DataAccessException("The encounter could not be saved.");
        }

        @Override
        public int countFor(int articleId) {
            return 0;
        }

        @Override
        public List<ArticleSummary> frequentProblems() {
            return List.of();
        }

        @Override
        public List<ArticleSummary> frequentProblemsInCategory(int categoryId) {
            return List.of();
        }
    }
}
