package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.service.ArticleCreationFixtures;
import com.devconnect.service.ArticleCreationFixtures.WiredArticles;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EditArticleFlowTest {

    private static final String EDIT_TEXT_OPTION = "1";
    private static final String ADD_SOLUTION_OPTION = "2";
    private static final String ADD_SNIPPET_OPTION = "3";
    private static final String EDIT_SOLUTION_OPTION = "4";
    private static final String ADD_TAGS_OPTION = "5";
    private static final String BACK_OPTION = "6";

    private WiredArticles wired;
    private User developer;
    private User admin;

    @BeforeEach
    void setUp() {
        wired = ArticleCreationFixtures.wiredArticles();
        developer = ArticleCreationFixtures.user(1, "alice", Role.DEVELOPER);
        admin = ArticleCreationFixtures.user(3, "ada", Role.ADMIN);
    }

    @Test
    void editingTitleWhileKeepingOtherFieldsSavesVersionTwo() {
        Article saved = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                EDIT_TEXT_OPTION, "Updated deadlock title", "", "", "", "", "Clarified the title", BACK_OPTION);
        EditArticleFlow flow = new EditArticleFlow(console, wired.service);

        boolean savedEdit = flow.run(developer, saved);

        Article updated = wired.articles.findById(saved.id()).orElseThrow();
        assertTrue(savedEdit);
        assertEquals(2, updated.currentVersion());
        assertEquals("Updated deadlock title", updated.title());
        assertEquals(saved.problemDescription(), updated.problemDescription());
        assertEquals(saved.environment(), updated.environment());
        assertEquals(saved.rootCause(), updated.rootCause());
        assertEquals(saved.troubleshootingSteps(), updated.troubleshootingSteps());
        assertTrue(console.capturedOutput().contains("Article updated. Version: 2"));
        assertFalse(console.capturedOutput().contains("at com.devconnect"));
    }

    @Test
    void keepingAllFieldsPrintsNoChangesAndLeavesVersionOne() {
        Article saved = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                EDIT_TEXT_OPTION, "", "", "", "", "", "", BACK_OPTION);
        EditArticleFlow flow = new EditArticleFlow(console, wired.service);

        boolean savedEdit = flow.run(developer, saved);

        Article unchanged = wired.articles.findById(saved.id()).orElseThrow();
        assertFalse(savedEdit);
        assertEquals(1, unchanged.currentVersion());
        assertEquals("Nightly batch deadlock", unchanged.title());
        assertTrue(wired.articleVersions.findByArticle(saved.id()).isEmpty());
        assertTrue(console.capturedOutput().contains("No changes to save"));
        assertFalse(console.capturedOutput().contains("at com.devconnect"));
    }

    @Test
    void changedTitleWithBlankNoteIsRefusedAndLeavesVersionOne() {
        Article saved = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                EDIT_TEXT_OPTION, "Updated deadlock title", "", "", "", "", "", BACK_OPTION);
        EditArticleFlow flow = new EditArticleFlow(console, wired.service);

        boolean savedEdit = flow.run(developer, saved);

        Article unchanged = wired.articles.findById(saved.id()).orElseThrow();
        assertFalse(savedEdit);
        assertEquals(1, unchanged.currentVersion());
        assertEquals("Nightly batch deadlock", unchanged.title());
        assertTrue(wired.articleVersions.findByArticle(saved.id()).isEmpty());
        assertTrue(console.capturedOutput().contains("Change note is required."));
        assertFalse(console.capturedOutput().contains("at com.devconnect"));
    }

    @Test
    void authorizationFailurePrintsTheMessageWithoutAStackTrace() {
        Article saved = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                EDIT_TEXT_OPTION, "Admin rewrite", "", "", "", "", "Should not save", BACK_OPTION);
        EditArticleFlow flow = new EditArticleFlow(console, wired.service);

        boolean savedEdit = flow.run(admin, saved);

        Article unchanged = wired.articles.findById(saved.id()).orElseThrow();
        String printed = console.capturedOutput();
        assertFalse(savedEdit);
        assertEquals(1, unchanged.currentVersion());
        assertTrue(printed.contains("Developer or reviewer permission is required."));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void displaysAllSixEditSubmenuOptions() {
        Article saved = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO(BACK_OPTION);
        EditArticleFlow flow = new EditArticleFlow(console, wired.service);

        flow.run(developer, saved);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("1. Edit text"));
        assertTrue(printed.contains("2. Add solution"));
        assertTrue(printed.contains("3. Add snippet"));
        assertTrue(printed.contains("4. Edit solution text"));
        assertTrue(printed.contains("5. Add tags"));
        assertTrue(printed.contains("6. Back"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void blankAddSolutionAndSnippetFieldsAreReprompted() {
        Article saved = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                ADD_SOLUTION_OPTION,
                "",
                "Retry with backoff",
                "  ",
                "Wait and retry the transaction.",
                "n",
                "Added a retry strategy",
                ADD_SNIPPET_OPTION,
                "2",
                "",
                "SQL",
                "SET lock_timeout = '5s';",
                "END",
                "",
                "Added a timeout snippet",
                BACK_OPTION);
        EditArticleFlow flow = new EditArticleFlow(console, wired.service);

        boolean savedEdit = flow.run(developer, saved);

        Article updated = wired.articles.findById(saved.id()).orElseThrow();
        String printed = console.capturedOutput();
        assertTrue(savedEdit);
        assertEquals(3, updated.currentVersion());
        assertEquals("Retry with backoff", updated.solutions().get(1).title());
        assertEquals("SQL", updated.solutions().get(1).snippets().getFirst().language());
        assertTrue(printed.contains(EditArticleFlow.SOLUTION_TITLE_REQUIRED));
        assertTrue(printed.contains(EditArticleFlow.SOLUTION_EXPLANATION_REQUIRED));
        assertTrue(printed.contains(EditArticleFlow.SNIPPET_LANGUAGE_REQUIRED));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void addSolutionThenAddSnippetUsesFreshUpdatedArticleAndReturnsTrue() {
        Article saved = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                ADD_SOLUTION_OPTION,
                "Retry with backoff",
                "Wait and retry the transaction.",
                "n",
                "Added a retry strategy",
                ADD_SNIPPET_OPTION,
                "2",
                "SQL",
                "SET lock_timeout = '5s';",
                "END",
                "Fail faster.",
                "Added a timeout snippet",
                BACK_OPTION);
        EditArticleFlow flow = new EditArticleFlow(console, wired.service);

        boolean savedEdit = flow.run(developer, saved);

        Article updated = wired.articles.findById(saved.id()).orElseThrow();
        assertTrue(savedEdit);
        assertEquals(3, updated.currentVersion());
        assertEquals(2, updated.solutions().size());
        assertEquals("Retry with backoff", updated.solutions().get(1).title());
        assertEquals(1, updated.solutions().get(1).snippets().size());
        assertEquals("SET lock_timeout = '5s';", updated.solutions().get(1).snippets().getFirst().codeText());
        assertTrue(console.capturedOutput().contains("Article updated. Version: 3"));
        assertFalse(console.capturedOutput().contains("at com.devconnect"));
    }

    @Test
    void editSolutionTextUpdatesTitleAndExplanation() {
        Article saved = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                EDIT_SOLUTION_OPTION,
                "1",
                "Use a single lock order",
                "Always lock parent, then child.",
                "Clarified the lock order",
                BACK_OPTION);
        EditArticleFlow flow = new EditArticleFlow(console, wired.service);

        boolean savedEdit = flow.run(developer, saved);

        Article updated = wired.articles.findById(saved.id()).orElseThrow();
        assertTrue(savedEdit);
        assertEquals("Use a single lock order", updated.solutions().getFirst().title());
        assertEquals("Always lock parent, then child.", updated.solutions().getFirst().explanation());
        assertTrue(console.capturedOutput().contains("Article updated. Version: 2"));
        assertFalse(console.capturedOutput().contains("at com.devconnect"));
    }

    @Test
    void addTagsSplitsCommaSeparatedTagsAndPrintsNewVersion() {
        Article saved = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                ADD_TAGS_OPTION, "locking, postgres", "Added related tags", BACK_OPTION);
        EditArticleFlow flow = new EditArticleFlow(console, wired.service);

        boolean savedEdit = flow.run(developer, saved);

        Article updated = wired.articles.findById(saved.id()).orElseThrow();
        assertTrue(savedEdit);
        assertEquals(2, updated.currentVersion());
        assertEquals(3, updated.tags().size());
        assertTrue(console.capturedOutput().contains("Article updated. Version: 2"));
        assertFalse(console.capturedOutput().contains("at com.devconnect"));
    }

    @Test
    void invalidSolutionExplanationPrintsMessageWithoutStackTraceAndStaysInSubmenu() {
        Article saved = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                ADD_SOLUTION_OPTION, "Retry with backoff", "", "/cancel", BACK_OPTION);
        EditArticleFlow flow = new EditArticleFlow(console, wired.service);

        boolean savedEdit = flow.run(developer, saved);

        String printed = console.capturedOutput();
        assertFalse(savedEdit);
        assertEquals(1, wired.articles.findById(saved.id()).orElseThrow().currentVersion());
        assertTrue(printed.contains("Solution explanation is required."));
        assertEquals(2, countOccurrences(printed, "Edit article"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void invalidSolutionChoiceRepromptsBeforeEditing() {
        Article saved = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                EDIT_SOLUTION_OPTION,
                "abc",
                "9",
                "1",
                "",
                "",
                "",
                BACK_OPTION);
        EditArticleFlow flow = new EditArticleFlow(console, wired.service);

        boolean savedEdit = flow.run(developer, saved);

        String printed = console.capturedOutput();
        assertFalse(savedEdit);
        assertTrue(printed.contains("Please enter a number."));
        assertTrue(printed.contains("Invalid option"));
        assertTrue(printed.contains("No changes to save"));
        assertEquals(1, wired.articles.findById(saved.id()).orElseThrow().currentVersion());
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void cancelDuringTitleEditLeavesArticleUnchangedAndReturnsToTheSubmenu() {
        Article saved = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                EDIT_TEXT_OPTION, "/cancel", BACK_OPTION);
        EditArticleFlow flow = new EditArticleFlow(console, wired.service);

        boolean savedEdit = flow.run(developer, saved);

        Article unchanged = wired.articles.findById(saved.id()).orElseThrow();
        String printed = console.capturedOutput();
        assertFalse(savedEdit);
        assertEquals(1, unchanged.currentVersion());
        assertEquals("Nightly batch deadlock", unchanged.title());
        assertTrue(printed.contains(InputCancel.CANCELLED_MESSAGE));
        assertEquals(2, countOccurrences(printed, "Edit article"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void cancelDuringAddSnippetLeavesArticleUnchanged() {
        Article saved = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                ADD_SNIPPET_OPTION,
                "1",
                "SQL",
                "SET lock_timeout = '5s';",
                "/back",
                BACK_OPTION);
        EditArticleFlow flow = new EditArticleFlow(console, wired.service);

        boolean savedEdit = flow.run(developer, saved);

        Article unchanged = wired.articles.findById(saved.id()).orElseThrow();
        assertFalse(savedEdit);
        assertEquals(1, unchanged.currentVersion());
        assertTrue(unchanged.solutions().getFirst().snippets().isEmpty());
        assertTrue(console.capturedOutput().contains(InputCancel.CANCELLED_MESSAGE));
        assertFalse(console.capturedOutput().contains("at com.devconnect"));
    }

    @Test
    void multiLineSnippetIsSavedIntact() {
        Article saved = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                ADD_SNIPPET_OPTION,
                "1",
                "SQL",
                "BEGIN;",
                "    LOCK TABLE accounts;",
                "END;",
                "END",
                "Lock parent first.",
                "Added a locking snippet",
                BACK_OPTION);
        EditArticleFlow flow = new EditArticleFlow(console, wired.service);

        boolean savedEdit = flow.run(developer, saved);

        Article updated = wired.articles.findById(saved.id()).orElseThrow();
        assertTrue(savedEdit);
        assertEquals(
                "BEGIN;\n    LOCK TABLE accounts;\nEND;",
                updated.solutions().getFirst().snippets().getFirst().codeText());
        assertTrue(console.capturedOutput().contains("Article updated. Version: 2"));
        assertFalse(console.capturedOutput().contains("at com.devconnect"));
    }

    @Test
    void backWithoutChangesReturnsFalse() {
        Article saved = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO(BACK_OPTION);
        EditArticleFlow flow = new EditArticleFlow(console, wired.service);

        boolean savedEdit = flow.run(developer, saved);

        assertFalse(savedEdit);
        assertEquals(1, wired.articles.findById(saved.id()).orElseThrow().currentVersion());
        assertTrue(wired.articleVersions.findByArticle(saved.id()).isEmpty());
    }

    private Article createArticle() {
        return wired.service.createArticle(developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));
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
