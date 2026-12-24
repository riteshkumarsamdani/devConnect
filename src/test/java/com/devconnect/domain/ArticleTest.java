package com.devconnect.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.exception.ValidationException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

class ArticleTest {

    @Test
    void authorCannotVerifyTheirOwnArticle() {
        User authorReviewer = DomainFixtures.reviewer();
        Article article = DomainFixtures.articleBy(authorReviewer);

        assertFalse(article.canBeVerifiedBy(authorReviewer));
    }

    @Test
    void anotherReviewerCanVerifyAnArticle() {
        Article article = DomainFixtures.articleBy(DomainFixtures.developer());

        assertTrue(article.canBeVerifiedBy(DomainFixtures.otherReviewer()));
    }

    @Test
    void anotherReviewerRemainsEligibleToVerifyAnAlreadyVerifiedArticle() {
        Article article = DomainFixtures.verifiedArticleBy(DomainFixtures.developer());

        assertTrue(article.canBeVerifiedBy(DomainFixtures.otherReviewer()));
        assertFalse(article.canBeVerifiedBy(DomainFixtures.developer()));
        assertEquals(VerificationStatus.VERIFIED, article.status());
    }

    @Test
    void developerCannotVerifyAnArticle() {
        Article article = DomainFixtures.articleBy(DomainFixtures.reviewer());

        assertFalse(article.canBeVerifiedBy(DomainFixtures.developer()));
    }

    @Test
    void adminCannotVerifyAnArticle() {
        Article article = DomainFixtures.articleBy(DomainFixtures.developer());

        assertFalse(article.canBeVerifiedBy(DomainFixtures.admin()));
    }

    @Test
    void authorCannotRateTheirOwnArticle() {
        User author = DomainFixtures.developer();
        Article article = DomainFixtures.articleBy(author);

        assertFalse(article.canBeRatedBy(author));
    }

    @Test
    void anotherDeveloperCanRateAnArticle() {
        Article article = DomainFixtures.articleBy(DomainFixtures.reviewer());

        assertTrue(article.canBeRatedBy(DomainFixtures.developer()));
    }

    @Test
    void resetToUnverifiedClearsAVerifiedStatus() {
        Article article = DomainFixtures.verifiedArticleBy(DomainFixtures.developer());

        article.resetToUnverified();

        assertEquals(VerificationStatus.UNVERIFIED, article.status());
    }

    @Test
    void addContributorIgnoresARepeatedContributor() {
        Article article = DomainFixtures.articleBy(DomainFixtures.developer());
        User editor = DomainFixtures.otherReviewer();

        article.addContributor(editor);
        article.addContributor(editor);

        assertEquals(1, article.contributors().size());
        assertTrue(article.contributors().contains(editor));
    }

    @Test
    void addContributorRefusesTheAuthor() {
        User author = DomainFixtures.developer();
        Article article = DomainFixtures.articleBy(author);

        assertThrows(ValidationException.class, () -> article.addContributor(author));
    }

    @Test
    void constructorRefusesTheAuthorAsAContributor() {
        User author = DomainFixtures.developer();

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> articleWithContributors(author, Set.of(author)));

        assertEquals("The article author cannot be added as a contributor.", exception.getMessage());
    }

    @Test
    void constructorKeepsANonAuthorContributor() {
        User author = DomainFixtures.developer();
        User contributor = DomainFixtures.otherReviewer();

        Article article = articleWithContributors(author, Set.of(contributor));

        assertEquals(1, article.contributors().size());
        assertTrue(article.contributors().contains(contributor));
    }

    @Test
    void nextVersionNumberFollowsTheAgreedIncrementConvention() {
        Article firstVersion = DomainFixtures.article(DomainFixtures.developer(), VerificationStatus.UNVERIFIED, 1);
        Article laterVersion = DomainFixtures.article(DomainFixtures.developer(), VerificationStatus.VERIFIED, 3);

        assertEquals(1, firstVersion.currentVersion());
        assertEquals(2, firstVersion.nextVersionNumber());
        assertEquals(4, laterVersion.nextVersionNumber());
    }

    @Test
    void contributorsPreserveInsertionOrderEvenWhenALaterContributorHasASmallerId() {
        User author = DomainFixtures.developer();
        User earlierContributor = DomainFixtures.otherReviewer();
        User laterContributorWithSmallerId = DomainFixtures.reviewer();
        LinkedHashSet<User> contributors = new LinkedHashSet<>();
        contributors.add(earlierContributor);
        contributors.add(laterContributorWithSmallerId);
        Article article = articleWithContributors(author, contributors);

        List<User> snapshot = List.copyOf(article.contributors());

        assertEquals(List.of(earlierContributor, laterContributorWithSmallerId), snapshot);
        assertThrows(
                UnsupportedOperationException.class,
                () -> article.contributors().add(DomainFixtures.admin()));
    }

    @Test
    void solutionsAndContributorsAreReturnedAsUnmodifiableCopies() {
        Article article = DomainFixtures.articleBy(DomainFixtures.developer());
        article.addContributor(DomainFixtures.otherReviewer());

        assertThrows(
                UnsupportedOperationException.class,
                () -> article.solutions().add(DomainFixtures.solutionBy(DomainFixtures.developer())));
        assertThrows(
                UnsupportedOperationException.class,
                () -> article.contributors().add(DomainFixtures.developer()));
        assertThrows(UnsupportedOperationException.class, () -> article.tags().clear());
    }

    @Test
    void constructorRejectsAnArticleWithoutASolution() {
        assertThrows(
                ValidationException.class,
                () -> new Article(
                        10,
                        "Nightly batch deadlock",
                        DomainFixtures.sqlCategory(),
                        "Two updates wait on each other.",
                        "",
                        "",
                        "Lock the parent row first.",
                        VerificationStatus.UNVERIFIED,
                        DomainFixtures.developer(),
                        1,
                        DomainFixtures.CREATED_AT,
                        DomainFixtures.CREATED_AT,
                        List.of(),
                        List.of(),
                        Set.of()));
    }

    private static Article articleWithContributors(User author, Set<User> contributors) {
        return new Article(
                10,
                "Nightly batch deadlock",
                DomainFixtures.sqlCategory(),
                "Two updates wait on each other.",
                "PostgreSQL 16",
                "Lock order differs between jobs.",
                "Lock the parent row first.",
                VerificationStatus.UNVERIFIED,
                author,
                1,
                DomainFixtures.CREATED_AT,
                DomainFixtures.CREATED_AT,
                List.of(DomainFixtures.solutionBy(author)),
                List.of(),
                contributors);
    }
}
