package com.devconnect.cli;

import java.time.Clock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.domain.Verification;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.ArticleDetails;
import com.devconnect.dto.ArticleDraft;
import com.devconnect.service.AccessPolicy;
import com.devconnect.service.ArticleCreationFixtures;
import com.devconnect.service.ArticleCreationFixtures.WiredArticles;
import com.devconnect.service.VerificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class VerifyArticleFlowTest {

    private WiredArticles wired;
    private User developer;
    private User reviewer;

    @BeforeEach
    void setUp() {
        wired = ArticleCreationFixtures.wiredArticles();
        developer = ArticleCreationFixtures.user(1, "alice", Role.DEVELOPER);
        reviewer = ArticleCreationFixtures.user(2, "rita", Role.REVIEWER);
    }

    @Test
    void reviewerVerifiesAnotherDevelopersArticle() {
        Article saved = createArticle(developer);
        ScriptedConsoleIO console = new ScriptedConsoleIO(String.valueOf(saved.id()), "1", "Checked on 3.2", "n");
        VerifyArticleFlow flow = verifyArticleFlow(console);
        String rendered = renderedArticle(reviewer, saved.id());

        flow.run(reviewer);

        String printed = console.capturedOutput();
        Verification latest = wired.verifications.findLatest(saved.id()).orElseThrow();
        assertTrue(printed.contains(VerifyArticleFlow.HEADING));
        assertTrue(printed.contains(rendered));
        assertTrue(printed.contains("Article " + saved.id() + " marked VERIFIED."));
        assertEquals(VerificationStatus.VERIFIED, latest.status());
        assertEquals("Checked on 3.2", latest.note());
        assertEquals(reviewer, latest.reviewer());
        assertEquals(VerificationStatus.VERIFIED, reload(saved).status());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void reviewerReturnsVerifiedArticleToUnverified() {
        Article saved = createArticle(developer);
        verificationService().setStatus(reviewer, saved.id(), VerificationStatus.VERIFIED, "Checked on 3.2");
        ScriptedConsoleIO console = new ScriptedConsoleIO(String.valueOf(saved.id()), "2", "Needs update", "n");
        VerifyArticleFlow flow = verifyArticleFlow(console);

        flow.run(reviewer);

        String printed = console.capturedOutput();
        Verification latest = wired.verifications.findLatest(saved.id()).orElseThrow();
        assertTrue(printed.contains("Article " + saved.id() + " marked UNVERIFIED."));
        assertEquals(VerificationStatus.UNVERIFIED, latest.status());
        assertEquals("Needs update", latest.note());
        assertEquals(VerificationStatus.UNVERIFIED, reload(saved).status());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void invalidStatusInputIsRepromptedBeforeTheArticleIsVerified() {
        Article saved = createArticle(developer);
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                String.valueOf(saved.id()), "abc", "9", "1", "Checked on 3.2", "n");
        VerifyArticleFlow flow = verifyArticleFlow(console);

        flow.run(reviewer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Please enter a number."));
        assertTrue(printed.contains(VerifyArticleFlow.INVALID_OPTION));
        assertTrue(printed.contains("Article " + saved.id() + " marked VERIFIED."));
        assertEquals(VerificationStatus.VERIFIED, reload(saved).status());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void authorReviewerSeesTheSelfVerificationRefusalWithoutAStackTrace() {
        Article saved = createArticle(reviewer);
        ScriptedConsoleIO console = new ScriptedConsoleIO(String.valueOf(saved.id()), "1", "Checked on 3.2");
        VerifyArticleFlow flow = verifyArticleFlow(console);

        flow.run(reviewer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("You cannot verify your own article"));
        assertEquals(VerificationStatus.UNVERIFIED, reload(saved).status());
        assertTrue(wired.verifications.findLatest(saved.id()).isEmpty());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void blankNotePrintsTheRequiredNoteMessageWithoutAStackTrace() {
        Article saved = createArticle(developer);
        ScriptedConsoleIO console = new ScriptedConsoleIO(String.valueOf(saved.id()), "1", "");
        VerifyArticleFlow flow = verifyArticleFlow(console);

        flow.run(reviewer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("A note is required"));
        assertEquals(VerificationStatus.UNVERIFIED, reload(saved).status());
        assertTrue(wired.verifications.findLatest(saved.id()).isEmpty());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void missingIdPrintsNotFoundWithoutAStackTrace() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("999");
        VerifyArticleFlow flow = verifyArticleFlow(console);

        flow.run(reviewer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Article 999 was not found."));
        assertFalse(printed.contains(VerifyArticleFlow.VERIFY_ANOTHER_PROMPT));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void blankArticleIdReturnsWithoutVerifying() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("");
        VerifyArticleFlow flow = verifyArticleFlow(console);

        flow.run(reviewer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(VerifyArticleFlow.HEADING));
        assertFalse(printed.contains("Article actions"));
        assertFalse(printed.contains(VerifyArticleFlow.VERIFY_ANOTHER_PROMPT));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void verifyAnotherLoopsOnYesShowsQueueAndExitsOnNo() {
        Article first = createArticle(developer);
        Article second = wired.service.createArticle(
                developer, ArticleCreationFixtures.completeDraft(wired.sql.id(), java.util.List.of("timeout"),
                        java.util.List.of(ArticleCreationFixtures.solutionWithoutSnippets())));
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                String.valueOf(first.id()),
                "1",
                "Checked on 3.2",
                "maybe",
                "y",
                String.valueOf(second.id()),
                "1",
                "Checked the timeout path",
                "n");
        VerifyArticleFlow flow = verifyArticleFlow(console);

        flow.run(reviewer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(VerifyArticleFlow.INVALID_YES_NO));
        assertTrue(printed.contains(ReviewQueueFlow.HEADING));
        assertTrue(printed.contains("Article " + first.id() + " marked VERIFIED."));
        assertTrue(printed.contains("Article " + second.id() + " marked VERIFIED."));
        assertEquals(VerificationStatus.VERIFIED, reload(first).status());
        assertEquals(VerificationStatus.VERIFIED, reload(second).status());
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void verifyAnotherPrintsEmptyQueueWhenNothingRemains() {
        Article saved = createArticle(developer);
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                String.valueOf(saved.id()), "1", "Checked on 3.2", "y");
        VerifyArticleFlow flow = verifyArticleFlow(console);

        flow.run(reviewer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Article " + saved.id() + " marked VERIFIED."));
        assertTrue(printed.contains(ReviewQueueFlow.EMPTY_MESSAGE));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void menuSevenCanReverifyAnAlreadyVerifiedArticle() {
        Article saved = createArticle(developer);
        verificationService().setStatus(reviewer, saved.id(), VerificationStatus.VERIFIED, "Checked on 3.2");
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                String.valueOf(saved.id()), "1", "Still valid after retest", "n");
        VerifyArticleFlow flow = verifyArticleFlow(console);

        flow.run(reviewer);

        String printed = console.capturedOutput();
        Verification latest = wired.verifications.findLatest(saved.id()).orElseThrow();
        assertTrue(printed.contains("Article " + saved.id() + " marked VERIFIED."));
        assertEquals("Still valid after retest", latest.note());
        assertEquals(VerificationStatus.VERIFIED, reload(saved).status());
        assertFalse(printed.contains("at com.devconnect"));
    }

    private VerifyArticleFlow verifyArticleFlow(ScriptedConsoleIO console) {
        return new VerifyArticleFlow(console, wired.service, verificationService(), new ArticleView());
    }

    private VerificationService verificationService() {
        return new VerificationService(
                new AccessPolicy(), wired.articles, wired.verifications, wired.transactions, Clock.systemUTC());
    }

    private Article createArticle(User author) {
        ArticleDraft draft = ArticleCreationFixtures.completeDraft(wired.sql.id());
        return wired.service.createArticle(author, draft);
    }

    private String renderedArticle(User actor, int articleId) {
        ArticleDetails details = wired.service.getArticleDetails(actor, articleId);
        return new ArticleView().render(details);
    }

    private Article reload(Article article) {
        return wired.articles.findById(article.id()).orElseThrow();
    }
}
