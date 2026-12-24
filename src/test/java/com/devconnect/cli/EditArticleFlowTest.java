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
                "Updated deadlock title", "", "", "", "", "Clarified the title");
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
        ScriptedConsoleIO console = new ScriptedConsoleIO("", "", "", "", "", "");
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
        ScriptedConsoleIO console = new ScriptedConsoleIO("Updated deadlock title", "", "", "", "", "");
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
                "Admin rewrite", "", "", "", "", "Should not save");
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

    private Article createArticle() {
        return wired.service.createArticle(developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));
    }
}
