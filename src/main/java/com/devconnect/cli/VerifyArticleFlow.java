package com.devconnect.cli;

import com.devconnect.domain.User;
import com.devconnect.domain.Verification;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.ArticleDetails;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.service.ArticleService;
import com.devconnect.service.VerificationService;
import java.util.Objects;

/**
 * Lets a reviewer mark someone else's article verified or unverified, with a required note.
 */
public final class VerifyArticleFlow {

    static final String HEADING = "Verify article";
    static final String ARTICLE_ID_PROMPT = "Article ID: ";
    static final String STATUS_PROMPT = "New status: ";
    static final String NOTE_PROMPT = "Verification note: ";
    static final String INVALID_OPTION = "Invalid option";
    private static final String VERIFIED_OPTION = "1. Verified";
    private static final String UNVERIFIED_OPTION = "2. Unverified";
    private static final int VERIFIED_SELECTION = 1;
    private static final int UNVERIFIED_SELECTION = 2;

    private final ConsoleIO console;
    private final ArticleService articleService;
    private final VerificationService verificationService;
    private final ArticleView articleView;

    public VerifyArticleFlow(
            ConsoleIO console,
            ArticleService articleService,
            VerificationService verificationService,
            ArticleView articleView) {
        this.console = Objects.requireNonNull(console, "console");
        this.articleService = Objects.requireNonNull(articleService, "articleService");
        this.verificationService = Objects.requireNonNull(verificationService, "verificationService");
        this.articleView = Objects.requireNonNull(articleView, "articleView");
    }

    public void run(User signedInUser) {
        console.print(HEADING);
        try {
            int articleId = console.readInt(ARTICLE_ID_PROMPT);
            ArticleDetails details = articleService.getArticleDetails(signedInUser, articleId);
            console.print(articleView.render(details));
            console.print("");
            VerificationStatus status = readStatus();
            String note = console.readOptional(NOTE_PROMPT);
            Verification saved = verificationService.setStatus(signedInUser, articleId, status, note);
            console.print("Article " + articleId + " marked " + saved.status() + ".");
            console.print("");
        } catch (AuthorizationException
                | ValidationException
                | NotFoundException
                | DataAccessException failure) {
            console.print(failure.getMessage());
            console.print("");
        }
    }

    private VerificationStatus readStatus() {
        console.print(VERIFIED_OPTION);
        console.print(UNVERIFIED_OPTION);
        while (true) {
            int selection = console.readInt(STATUS_PROMPT);
            if (selection == VERIFIED_SELECTION) {
                return VerificationStatus.VERIFIED;
            }
            if (selection == UNVERIFIED_SELECTION) {
                return VerificationStatus.UNVERIFIED;
            }
            console.print(INVALID_OPTION);
        }
    }
}
