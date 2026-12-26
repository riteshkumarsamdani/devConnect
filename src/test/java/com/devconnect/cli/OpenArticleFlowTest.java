package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.service.ArticleCreationFixtures;
import com.devconnect.service.ArticleCreationFixtures.WiredArticles;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OpenArticleFlowTest {

    private static final String EDIT_OPTION = "1";
    private static final String VERSION_HISTORY_OPTION = "2";
    private static final String BACK_OPTION = "3";
    private static final String GO_BACK_FROM_HISTORY = "0";
    private static final String EDIT_TEXT_OPTION = "1";
    private static final String EDIT_BACK_OPTION = "6";

    private WiredArticles wired;
    private User developer;

    @BeforeEach
    void setUp() {
        wired = ArticleCreationFixtures.wiredArticles();
        developer = ArticleCreationFixtures.user(1, "alice", Role.DEVELOPER);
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
        assertTrue(printed.contains("3. Back"));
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

    private Article createArticle() {
        return wired.service.createArticle(developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));
    }

    private OpenArticleFlow openArticleFlow(ScriptedConsoleIO console) {
        return new OpenArticleFlow(
                console,
                wired.service,
                new ArticleView(),
                new EditArticleFlow(console, wired.service),
                new VersionHistoryFlow(console, wired.service));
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
}
