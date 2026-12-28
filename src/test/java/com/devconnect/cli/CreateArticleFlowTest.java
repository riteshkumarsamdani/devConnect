package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.exception.EndOfInputException;

import com.devconnect.domain.Article;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.service.AccessPolicy;
import com.devconnect.service.ArticleCreationFixtures;
import com.devconnect.service.ArticleCreationFixtures.WiredArticles;
import com.devconnect.service.CategoryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CreateArticleFlowTest {

    private WiredArticles wired;
    private User developer;

    @BeforeEach
    void setUp() {
        wired = ArticleCreationFixtures.wiredArticles();
        developer = ArticleCreationFixtures.user(1, "alice", Role.DEVELOPER);
    }

    private CategoryService categoryService() {
        return new CategoryService(new AccessPolicy(), wired.categories);
    }

    @Test
    void successfulCreationPrintsTheArticleId() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                "Nightly batch deadlock",
                "1",
                "Two updates wait on each other.",
                "PostgreSQL 16",
                "Lock order differs between jobs.",
                "Lock the parent row first.",
                "deadlock",
                "",
                "Lock tables in a fixed order",
                "Acquire locks from parent to child.",
                "n",
                "n");
        CreateArticleFlow flow = new CreateArticleFlow(console, wired.service, categoryService());

        flow.run(developer);

        String printed = console.capturedOutput();
        Article saved = wired.articles.findById(1).orElseThrow();
        assertTrue(printed.contains(CreateArticleFlow.HEADING));
        assertTrue(printed.contains(CreateArticleFlow.SAVED_PREFIX + saved.id()));
        assertEquals("Nightly batch deadlock", saved.title());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void invalidInputDisplaysTheValidationMessage() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("", "/cancel");
        CreateArticleFlow flow = new CreateArticleFlow(console, wired.service, categoryService());

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Title is required."));
        assertTrue(printed.contains(InputCancel.CANCELLED_MESSAGE));
        assertTrue(wired.articles.findAll().isEmpty());
        assertFalse(printed.contains(CreateArticleFlow.SAVED_PREFIX));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void cancelMidCreateReturnsCleanlyWithoutSaving() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                "Nightly batch deadlock",
                "1",
                "/cancel");
        CreateArticleFlow flow = new CreateArticleFlow(console, wired.service, categoryService());

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(InputCancel.CANCELLED_MESSAGE));
        assertTrue(wired.articles.findAll().isEmpty());
        assertFalse(printed.contains(CreateArticleFlow.SAVED_PREFIX));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void blankRequiredFieldIsRepromptedBeforeLaterPrompts() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                "",
                "Nightly batch deadlock",
                "1",
                "Two updates wait on each other.",
                "PostgreSQL 16",
                "Lock order differs between jobs.",
                "Lock the parent row first.",
                "deadlock",
                "",
                "Lock tables in a fixed order",
                "Acquire locks from parent to child.",
                "n",
                "n");
        CreateArticleFlow flow = new CreateArticleFlow(console, wired.service, categoryService());

        flow.run(developer);

        String printed = console.capturedOutput();
        Article saved = wired.articles.findById(1).orElseThrow();
        assertTrue(printed.contains("Title is required."));
        assertTrue(printed.indexOf("Title is required.") < printed.indexOf("Technology category:"));
        assertEquals("Nightly batch deadlock", saved.title());
        assertTrue(printed.contains(CreateArticleFlow.SAVED_PREFIX + saved.id()));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void multiLineSnippetEndingWithEndPersistsJoinedLines() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                "Nightly batch deadlock",
                "1",
                "Two updates wait on each other.",
                "PostgreSQL 16",
                "Lock order differs between jobs.",
                "Lock the parent row first.",
                "deadlock",
                "",
                "Lock tables in a fixed order",
                "Acquire locks from parent to child.",
                "y",
                "SQL",
                "BEGIN;",
                "    LOCK TABLE accounts;",
                "END;",
                "END",
                "Lock parent first.",
                "n",
                "n");
        CreateArticleFlow flow = new CreateArticleFlow(console, wired.service, categoryService());

        flow.run(developer);

        Article saved = wired.articles.findById(1).orElseThrow();
        assertEquals(
                "BEGIN;\n    LOCK TABLE accounts;\nEND;",
                saved.solutions().getFirst().snippets().getFirst().codeText());
        assertTrue(console.capturedOutput().contains(CreateArticleFlow.SAVED_PREFIX + saved.id()));
        assertFalse(console.capturedOutput().contains("at com.devconnect"));
    }

    @Test
    void indentedFirstSnippetLineIsPersistedWithoutTrimming() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                "Nightly batch deadlock",
                "1",
                "Two updates wait on each other.",
                "PostgreSQL 16",
                "Lock order differs between jobs.",
                "Lock the parent row first.",
                "deadlock",
                "",
                "Lock tables in a fixed order",
                "Acquire locks from parent to child.",
                "y",
                "SQL",
                "    LOCK TABLE accounts;",
                "END",
                "Lock parent first.",
                "n",
                "n");
        CreateArticleFlow flow = new CreateArticleFlow(console, wired.service, categoryService());

        flow.run(developer);

        Article saved = wired.articles.findById(1).orElseThrow();
        assertEquals(
                "    LOCK TABLE accounts;",
                saved.solutions().getFirst().snippets().getFirst().codeText());
        assertTrue(console.capturedOutput().contains(CreateArticleFlow.SAVED_PREFIX + saved.id()));
        assertFalse(console.capturedOutput().contains("at com.devconnect"));
    }

    @Test
    void abandonedCreateArticleOnEndOfInputPropagatesAndWritesNothing() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                "Nightly batch deadlock",
                "1",
                "Two updates wait on each other.");
        CreateArticleFlow flow = new CreateArticleFlow(console, wired.service, categoryService());

        assertThrows(EndOfInputException.class, () -> flow.run(developer));

        assertTrue(wired.articles.findAll().isEmpty());
        assertTrue(wired.articleVersions.findByArticle(1).isEmpty());
        assertTrue(wired.articleVersions.find(1, 1).isEmpty());
        assertEquals(1, wired.tags.findOrCreate("eof-write-probe").id());
    }
}
