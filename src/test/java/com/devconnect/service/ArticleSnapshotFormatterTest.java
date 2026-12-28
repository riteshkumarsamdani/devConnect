package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.Category;
import com.devconnect.domain.CodeSnippet;
import com.devconnect.domain.Role;
import com.devconnect.domain.Solution;
import com.devconnect.domain.Tag;
import com.devconnect.domain.User;
import com.devconnect.domain.VerificationStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ArticleSnapshotFormatterTest {

    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 22, 9, 15);
    private static final LocalDateTime UPDATED_AT = LocalDateTime.of(2026, 12, 23, 11, 45);

    @Test
    void formatsCompleteArticleWithSolutionsAndSnippets() {
        Article article = completeArticle("PostgreSQL 16", "Lock order differs between jobs.");

        String snapshot = ArticleSnapshotFormatter.format(article);

        assertTrue(snapshot.contains("Title: Nightly batch deadlock"));
        assertTrue(snapshot.contains("Technology: SQL"));
        assertTrue(snapshot.contains("Tags: deadlock"));
        assertTrue(snapshot.contains("Problem:\nTwo updates wait on each other."));
        assertTrue(snapshot.contains("Environment:\nPostgreSQL 16"));
        assertTrue(snapshot.contains("Root cause:\nLock order differs between jobs."));
        assertTrue(snapshot.contains("Troubleshooting steps:\nLock the parent row first."));
        assertTrue(snapshot.contains("1. Lock tables in a fixed order"));
        assertTrue(snapshot.contains("Acquire locks from parent to child."));
        assertTrue(snapshot.contains("Snippet (SQL):\nLOCK TABLE parent;\nLock parent first."));
        assertTrue(snapshot.contains("Snippet (SQL):\nLOCK TABLE child;"));
        assertTrue(snapshot.contains("2. Retry the batch"));
        assertTrue(snapshot.contains("Restart the failed job."));
        assertFalse(snapshot.contains("LOCK TABLE child;\n\n"));
        assertEquals(snapshot.stripTrailing(), snapshot);
    }

    @Test
    void usesUnixLineBreaksIndependentOfTheHost() {
        String snapshot = ArticleSnapshotFormatter.format(completeArticle("PostgreSQL 16", "Lock order"));

        assertTrue(snapshot.contains("\n"));
        assertFalse(snapshot.contains("\r\n"));
        assertFalse(snapshot.contains("\r"));
    }

    @Test
    void blankEnvironmentAndRootCauseRenderAsNotSpecified() {
        Article article = completeArticle("", "  ");

        String snapshot = ArticleSnapshotFormatter.format(article);

        assertTrue(snapshot.contains("Environment:\nNot specified"));
        assertTrue(snapshot.contains("Root cause:\nNot specified"));
    }

    @Test
    void sortsTagsByNormalizedNameAndPrintsNoneWhenEmpty() {
        Article tagged = completeArticle("PostgreSQL 16", "Lock order differs between jobs.");
        Article unsorted = new Article(
                tagged.id(),
                tagged.title(),
                tagged.category(),
                tagged.problemDescription(),
                tagged.environment(),
                tagged.rootCause(),
                tagged.troubleshootingSteps(),
                tagged.status(),
                tagged.author(),
                tagged.currentVersion(),
                tagged.createdAt(),
                tagged.updatedAt(),
                tagged.solutions(),
                List.of(new Tag(2, "Locking"), new Tag(1, "deadlock")),
                tagged.contributors());
        Article untagged = new Article(
                tagged.id(),
                tagged.title(),
                tagged.category(),
                tagged.problemDescription(),
                tagged.environment(),
                tagged.rootCause(),
                tagged.troubleshootingSteps(),
                tagged.status(),
                tagged.author(),
                tagged.currentVersion(),
                tagged.createdAt(),
                tagged.updatedAt(),
                tagged.solutions(),
                List.of(),
                tagged.contributors());

        String sortedSnapshot = ArticleSnapshotFormatter.format(unsorted);
        String emptySnapshot = ArticleSnapshotFormatter.format(untagged);

        assertTrue(sortedSnapshot.contains("Tags: deadlock, Locking"));
        assertTrue(emptySnapshot.contains("Tags: None"));
    }

    @Test
    void omitsStatusVersionTimestampsEmailAndPasswordHash() {
        Article article = completeArticle("PostgreSQL 16", "Lock order differs between jobs.");

        String snapshot = ArticleSnapshotFormatter.format(article);

        assertFalse(snapshot.contains("UNVERIFIED"));
        assertFalse(snapshot.contains("VERIFIED"));
        assertFalse(snapshot.contains("42"));
        assertFalse(snapshot.contains(UPDATED_AT.toString()));
        assertFalse(snapshot.contains("alice@devconnect.local"));
        assertFalse(snapshot.contains("stored-hash-"));
        assertEquals(snapshot.stripTrailing(), snapshot);
    }

    private static Article completeArticle(String environment, String rootCause) {
        User author = ArticleCreationFixtures.user(1, "alice", Role.DEVELOPER);
        Category sql = new Category(1, "SQL");
        Solution first = new Solution(
                1,
                "Lock tables in a fixed order",
                "Acquire locks from parent to child.",
                author,
                CREATED_AT,
                List.of(
                        new CodeSnippet(1, "SQL", "LOCK TABLE parent;", "Lock parent first."),
                        new CodeSnippet(2, "SQL", "LOCK TABLE child;", "")));
        Solution second = new Solution(
                2, "Retry the batch", "Restart the failed job.", author, CREATED_AT, List.of());
        return new Article(
                7,
                "Nightly batch deadlock",
                sql,
                "Two updates wait on each other.",
                environment,
                rootCause,
                "Lock the parent row first.",
                VerificationStatus.UNVERIFIED,
                author,
                42,
                CREATED_AT,
                UPDATED_AT,
                List.of(first, second),
                List.of(new Tag(1, "deadlock")),
                Set.of());
    }
}
