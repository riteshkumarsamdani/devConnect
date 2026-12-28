package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.ArticleVersion;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.dto.ArticleEdit;
import com.devconnect.service.ArticleCreationFixtures;
import com.devconnect.service.ArticleCreationFixtures.WiredArticles;
import com.devconnect.service.ArticleSnapshotFormatter;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class VersionHistoryFlowTest {

    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final String GO_BACK = "0";

    private WiredArticles wired;
    private User developer;
    private User reviewer;
    private User admin;

    @BeforeEach
    void setUp() {
        wired = ArticleCreationFixtures.wiredArticles();
        developer = ArticleCreationFixtures.user(1, "alice", Role.DEVELOPER);
        reviewer = ArticleCreationFixtures.user(2, "rita", Role.REVIEWER);
        admin = ArticleCreationFixtures.user(3, "ada", Role.ADMIN);
    }

    @Test
    void versionThreeHistoryListsRowsOneTwoAndTheLiveCurrentRow() {
        Article original = createArticle();
        Article current = editToVersionThree(original);
        ArticleVersion versionOne = wired.articleVersions.find(current.id(), 1).orElseThrow();
        ArticleVersion versionTwo = wired.articleVersions.find(current.id(), 2).orElseThrow();
        ScriptedConsoleIO console = new ScriptedConsoleIO(GO_BACK);
        VersionHistoryFlow flow = new VersionHistoryFlow(console, wired.service);

        flow.run(developer, current);

        String printed = console.capturedOutput();
        List<String> table = TableFormatter.format(
                List.of("Version", "Saved at", "Editor", "Change note"),
                List.of(
                        historyRow(versionOne),
                        historyRow(versionTwo),
                        List.of("v3", "Current", "-", "Latest live version")));
        assertTrue(printed.contains(VersionHistoryFlow.HEADING));
        assertTrue(printed.contains(table.get(0)));
        assertTrue(printed.contains(table.get(1)));
        assertTrue(printed.contains(table.get(2)));
        assertTrue(printed.contains(table.get(3)));
        assertFalse(printed.contains("Edit article"));
        assertFalse(printed.contains("Delete"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void selectingVersionOnePrintsTheOriginalSnapshotWithoutEditOptions() {
        Article original = createArticle();
        Article current = editToVersionThree(original);
        ArticleVersion versionOne = wired.articleVersions.find(current.id(), 1).orElseThrow();
        ScriptedConsoleIO console = new ScriptedConsoleIO("1", GO_BACK);
        VersionHistoryFlow flow = new VersionHistoryFlow(console, wired.service);

        flow.run(developer, current);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Version 1"));
        assertTrue(printed.contains("Saved at: " + TIMESTAMP.format(versionOne.savedAt())));
        assertTrue(printed.contains("Editor: " + versionOne.editor().fullName()));
        assertTrue(printed.contains("Change note: " + versionOne.changeNote()));
        assertTrue(printed.contains(ArticleSnapshotFormatter.format(original)));
        assertTrue(printed.contains("Title: Nightly batch deadlock"));
        assertTrue(printed.contains("Two updates wait on each other."));
        assertTrue(printed.contains("Lock tables in a fixed order"));
        assertFalse(printed.contains("Edit article"));
        assertFalse(printed.contains("Delete"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void selectingTheCurrentVersionPrintsTheLiveArticleSnapshot() {
        Article current = editToVersionThree(createArticle());
        ScriptedConsoleIO console = new ScriptedConsoleIO("3", GO_BACK);
        VersionHistoryFlow flow = new VersionHistoryFlow(console, wired.service);

        flow.run(developer, current);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Version 3 (current)"));
        assertTrue(printed.contains(ArticleSnapshotFormatter.format(current)));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void missingVersionPrintsNotFoundAndAllowsGoingBack() {
        Article current = editToVersionThree(createArticle());
        ScriptedConsoleIO console = new ScriptedConsoleIO("7", GO_BACK);
        VersionHistoryFlow flow = new VersionHistoryFlow(console, wired.service);

        flow.run(developer, current);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Version 7 was not found."));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
        assertEquals(2, wired.articleVersions.findByArticle(current.id()).size());
        assertEquals(3, wired.articles.findById(current.id()).orElseThrow().currentVersion());
    }

    @Test
    void nonNumericVersionInputIsRepromptedThenGoBackExits() {
        Article current = editToVersionThree(createArticle());
        ScriptedConsoleIO console = new ScriptedConsoleIO("abc", GO_BACK);
        VersionHistoryFlow flow = new VersionHistoryFlow(console, wired.service);

        flow.run(developer, current);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Please enter a number."));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void adminIsRefusedBeforeTheVersionPrompt() {
        Article current = createArticle();
        ScriptedConsoleIO console = new ScriptedConsoleIO();
        VersionHistoryFlow flow = new VersionHistoryFlow(console, wired.service);

        flow.run(admin, current);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Developer or reviewer permission is required."));
        assertFalse(printed.contains(VersionHistoryFlow.VERSION_PROMPT));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    private Article createArticle() {
        return wired.service.createArticle(developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));
    }

    private Article editToVersionThree(Article original) {
        wired.service.editArticle(developer, original.id(), editedTitle("First revision"), "Initial clarification");
        wired.service.editArticle(reviewer, original.id(), editedTitle("Second revision"), "Second clarification");
        return wired.articles.findById(original.id()).orElseThrow();
    }

    private static List<String> historyRow(ArticleVersion version) {
        return List.of(
                "v" + version.versionNumber(),
                TIMESTAMP.format(version.savedAt()),
                version.editor().fullName(),
                version.changeNote());
    }

    private static ArticleEdit editedTitle(String title) {
        return new ArticleEdit(
                title,
                "Two updates wait on each other.",
                "PostgreSQL 16",
                "Lock order differs between jobs.",
                "Lock the parent row first.");
    }
}
