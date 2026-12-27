package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.ArticleVersion;
import com.devconnect.domain.Category;
import com.devconnect.domain.CodeSnippet;
import com.devconnect.domain.Role;
import com.devconnect.domain.Solution;
import com.devconnect.domain.Tag;
import com.devconnect.domain.User;
import com.devconnect.domain.Verification;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.ArticleDetails;
import com.devconnect.dto.RatingSummary;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ArticleViewTest {

    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 21, 10, 0);
    private static final LocalDateTime UPDATED_AT = LocalDateTime.of(2026, 12, 22, 16, 30);
    private static final LocalDateTime SAVED_AT = LocalDateTime.of(2026, 12, 21, 10, 0);
    private static final LocalDateTime REVIEWED_AT = LocalDateTime.of(2026, 12, 22, 14, 0);

    private final ArticleView articleView = new ArticleView();

    @Test
    void rendersACompleteArticleWithVerificationAndHistory() {
        ArticleDetails details = completeDetails();

        String rendered = articleView.render(details);

        assertTrue(rendered.contains("Article #7: Nightly batch deadlock"));
        assertTrue(rendered.contains("Technology: SQL"));
        assertTrue(rendered.contains("Version: 2"));
        assertTrue(rendered.contains("Status: VERIFIED"));
        assertTrue(rendered.contains("Decision: VERIFIED"));
        assertTrue(rendered.contains("Author: alice Example"));
        assertTrue(rendered.contains("Contributors: cara Example"));
        assertTrue(rendered.contains("Tags: deadlock, locking"));
        assertTrue(rendered.contains("Created: 2026-12-21 10:00"));
        assertTrue(rendered.contains("Updated: 2026-12-22 16:30"));
        assertTrue(rendered.contains("Problem:"));
        assertTrue(rendered.contains("Two updates wait on each other."));
        assertTrue(rendered.contains("Environment:"));
        assertTrue(rendered.contains("PostgreSQL 16"));
        assertTrue(rendered.contains("Root cause:"));
        assertTrue(rendered.contains("Lock order differs between jobs."));
        assertTrue(rendered.contains("Troubleshooting steps:"));
        assertTrue(rendered.contains("Lock the parent row first."));
        assertTrue(rendered.contains("1. Lock tables in a fixed order"));
        assertTrue(rendered.contains("2. Retry the later job"));
        assertTrue(rendered.contains("Snippet (SQL):"));
        assertTrue(rendered.contains("LOCK TABLE parent;"));
        assertTrue(rendered.contains("Lock parent first."));
        assertTrue(rendered.contains("Reviewer: rita Example"));
        assertTrue(rendered.contains("Reviewed at: 2026-12-22 14:00"));
        assertTrue(rendered.contains("Note: Reproduced the fix."));
        assertTrue(rendered.contains("v1 | 2026-12-21 10:00 | alice Example | Initial draft"));
        assertTrue(rendered.contains("v2 (current)"));
    }

    @Test
    void rendersAMinimalVersionOneArticle() {
        ArticleDetails details = minimalDetails();

        String rendered = articleView.render(details);
        String nl = System.lineSeparator();

        assertTrue(rendered.contains("Environment:" + nl + ArticleView.NOT_SPECIFIED));
        assertTrue(rendered.contains("Root cause:" + nl + ArticleView.NOT_SPECIFIED));
        assertTrue(rendered.contains("Contributors: " + ArticleView.NONE));
        assertTrue(rendered.contains("Tags: " + ArticleView.NONE));
        assertFalse(rendered.contains("Snippet ("));
        assertTrue(rendered.contains(ArticleView.NO_VERIFICATION));
        assertTrue(rendered.contains("v1 (current)"));
        assertFalse(rendered.contains("v1 |"));
    }

    @Test
    void omitsABlankSnippetExplanationLine() {
        ArticleDetails details = detailsWithBlankSnippetExplanation();

        String rendered = articleView.render(details);
        String nl = System.lineSeparator();

        assertTrue(rendered.contains("   Snippet (SQL):" + nl + "     | LOCK TABLE parent;" + nl));
        assertFalse(rendered.contains("     | LOCK TABLE parent;" + nl + "     "));
        assertTrue(rendered.contains("Verification:" + nl + ArticleView.NO_VERIFICATION));
    }

    @Test
    void keepsUnverifiedArticleStatusDistinctFromAPreviousVerificationRecord() {
        ArticleDetails details = unverifiedArticleWithPreviousVerification();

        String rendered = articleView.render(details);

        assertTrue(rendered.contains("Status: UNVERIFIED"));
        assertTrue(rendered.contains("Verification:" + System.lineSeparator() + "Decision: VERIFIED"));
        assertTrue(rendered.contains("Reviewer: rita Example"));
        assertTrue(rendered.contains("Note: Reproduced the fix."));
        assertFalse(rendered.contains(ArticleView.NO_VERIFICATION));
    }

    @Test
    void rendersZeroEncountersAndOmitsPasswordHashes() {
        String rendered = articleView.render(completeDetails());

        assertTrue(rendered.contains("Rating: " + ArticleView.NO_RATINGS));
        assertTrue(rendered.contains("Encounters: 0"));
        assertFalse(rendered.contains("0.0"));
        assertFalse(rendered.contains("stored-hash-"));
        assertFalse(rendered.contains("password"));
    }

    @Test
    void rendersNonZeroEncounterCount() {
        String rendered = articleView.render(detailsWithEncounterCount(3));

        assertTrue(rendered.contains("Encounters: 3"));
    }

    @Test
    void unratedArticleRendersNoRatingsYet() {
        String rendered = articleView.render(minimalDetails());

        assertTrue(rendered.contains("Rating: " + ArticleView.NO_RATINGS));
        assertFalse(rendered.contains("0.0"));
    }

    @Test
    void singleRatingRendersSingularRatingLabel() {
        String rendered = articleView.render(detailsWithRating(new RatingSummary(Optional.of(4.0), 1)));

        assertTrue(rendered.contains("Rating: 4.0 (1 rating)"));
        assertFalse(rendered.contains("1 ratings"));
    }

    @Test
    void multipleRatingsRenderPluralRatingsLabelAndOneDecimal() {
        String rendered = articleView.render(detailsWithRating(new RatingSummary(Optional.of(4.5), 2)));

        assertTrue(rendered.contains("Rating: 4.5 (2 ratings)"));
    }

    private static ArticleDetails completeDetails() {
        User author = user(1, "alice", Role.DEVELOPER);
        User contributor = user(4, "cara", Role.DEVELOPER);
        User reviewer = user(2, "rita", Role.REVIEWER);
        Article article = article(
                7,
                author,
                VerificationStatus.VERIFIED,
                2,
                "PostgreSQL 16",
                "Lock order differs between jobs.",
                List.of(new Tag(1, "deadlock"), new Tag(2, "locking")),
                Set.of(contributor),
                List.of(
                        solutionWithSnippet(
                                author,
                                new CodeSnippet(1, "SQL", "LOCK TABLE parent;", "Lock parent first.")),
                        solutionWithoutSnippet(
                                author, "Retry the later job", "Run the second update after the first commits.")));
        return new ArticleDetails(
                article,
                author.fullName(),
                List.of(contributor.fullName()),
                Optional.of(verification(article.id(), reviewer, VerificationStatus.VERIFIED)),
                List.of(history(article.id(), author)),
                RatingSummary.none(),
                0);
    }

    private static ArticleDetails minimalDetails() {
        User author = user(1, "alice", Role.DEVELOPER);
        Article article = article(
                1,
                author,
                VerificationStatus.UNVERIFIED,
                1,
                "",
                "",
                List.of(),
                Set.of(),
                List.of(solutionWithoutSnippet(
                        author, "Lock tables in a fixed order", "Acquire locks from parent to child.")));
        return new ArticleDetails(
                article, author.fullName(), List.of(), Optional.empty(), List.of(), RatingSummary.none(), 0);
    }

    private static ArticleDetails detailsWithBlankSnippetExplanation() {
        User author = user(1, "alice", Role.DEVELOPER);
        Article article = article(
                1,
                author,
                VerificationStatus.UNVERIFIED,
                1,
                "PostgreSQL 16",
                "Lock order differs between jobs.",
                List.of(),
                Set.of(),
                List.of(solutionWithSnippet(author, new CodeSnippet(1, "SQL", "LOCK TABLE parent;", ""))));
        return new ArticleDetails(
                article, author.fullName(), List.of(), Optional.empty(), List.of(), RatingSummary.none(), 0);
    }

    private static ArticleDetails unverifiedArticleWithPreviousVerification() {
        User author = user(1, "alice", Role.DEVELOPER);
        User reviewer = user(2, "rita", Role.REVIEWER);
        Article article = article(
                3,
                author,
                VerificationStatus.UNVERIFIED,
                1,
                "PostgreSQL 16",
                "Lock order differs between jobs.",
                List.of(),
                Set.of(),
                List.of(solutionWithoutSnippet(
                        author, "Lock tables in a fixed order", "Acquire locks from parent to child.")));
        return new ArticleDetails(
                article,
                author.fullName(),
                List.of(),
                Optional.of(verification(article.id(), reviewer, VerificationStatus.VERIFIED)),
                List.of(),
                RatingSummary.none(),
                0);
    }

    private static ArticleDetails detailsWithRating(RatingSummary ratingSummary) {
        User author = user(1, "alice", Role.DEVELOPER);
        Article article = article(
                1,
                author,
                VerificationStatus.UNVERIFIED,
                1,
                "",
                "",
                List.of(),
                Set.of(),
                List.of(solutionWithoutSnippet(
                        author, "Lock tables in a fixed order", "Acquire locks from parent to child.")));
        return new ArticleDetails(
                article, author.fullName(), List.of(), Optional.empty(), List.of(), ratingSummary, 0);
    }

    private static ArticleDetails detailsWithEncounterCount(int encounterCount) {
        User author = user(1, "alice", Role.DEVELOPER);
        Article article = article(
                1,
                author,
                VerificationStatus.UNVERIFIED,
                1,
                "",
                "",
                List.of(),
                Set.of(),
                List.of(solutionWithoutSnippet(
                        author, "Lock tables in a fixed order", "Acquire locks from parent to child.")));
        return new ArticleDetails(
                article,
                author.fullName(),
                List.of(),
                Optional.empty(),
                List.of(),
                RatingSummary.none(),
                encounterCount);
    }

    private static Article article(
            int id,
            User author,
            VerificationStatus status,
            int currentVersion,
            String environment,
            String rootCause,
            List<Tag> tags,
            Set<User> contributors,
            List<Solution> solutions) {
        return new Article(
                id,
                "Nightly batch deadlock",
                new Category(1, "SQL"),
                "Two updates wait on each other.",
                environment,
                rootCause,
                "Lock the parent row first.",
                status,
                author,
                currentVersion,
                CREATED_AT,
                UPDATED_AT,
                solutions,
                tags,
                contributors);
    }

    private static Solution solutionWithSnippet(User author, CodeSnippet snippet) {
        return new Solution(
                1,
                "Lock tables in a fixed order",
                "Acquire locks from parent to child.",
                author,
                CREATED_AT,
                List.of(snippet));
    }

    private static Solution solutionWithoutSnippet(User author, String title, String explanation) {
        return new Solution(2, title, explanation, author, CREATED_AT, List.of());
    }

    private static ArticleVersion history(int articleId, User editor) {
        return new ArticleVersion(1, articleId, 1, "Initial snapshot", "Initial draft", editor, SAVED_AT);
    }

    private static Verification verification(int articleId, User reviewer, VerificationStatus status) {
        return new Verification(1, articleId, status, reviewer, "Reproduced the fix.", REVIEWED_AT);
    }

    private static User user(int id, String username, Role role) {
        return new User(
                id,
                username + " Example",
                username,
                username + "@devconnect.local",
                "stored-hash-" + username,
                role,
                true);
    }
}
