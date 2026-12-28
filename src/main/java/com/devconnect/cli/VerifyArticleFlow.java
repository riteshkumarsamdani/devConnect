package com.devconnect.cli;

import com.devconnect.domain.User;
import com.devconnect.domain.Verification;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.ArticleDetails;
import com.devconnect.dto.ReviewQueueItem;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.service.ArticleService;
import com.devconnect.service.VerificationService;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.OptionalInt;

/**
 * Lets a reviewer mark someone else's article verified or unverified, with a required note.
 */
public final class VerifyArticleFlow {

    static final String HEADING = "Verify article";
    static final String ARTICLE_ID_PROMPT = "Article ID (blank to go back): ";
    static final String FOLLOW_UP_ID_PROMPT = "Article ID (blank to go back): ";
    static final String STATUS_PROMPT = "New status: ";
    static final String NOTE_PROMPT = "Verification note: ";
    static final String INVALID_OPTION = "Invalid option";
    static final String VERIFY_ANOTHER_PROMPT = "Verify another? (y/n): ";
    static final String INVALID_YES_NO = "Please enter y or n.";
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
        OptionalInt articleId = readArticleId(ARTICLE_ID_PROMPT);
        if (articleId.isEmpty()) {
            return;
        }
        if (verifyById(signedInUser, articleId.getAsInt(), false)) {
            offerVerifyAnother(signedInUser, false);
        }
    }

    /**
     * Verifies a known article id. When {@code restrictFollowUpToQueue} is true, later IDs in the
     * {@code Verify another?} loop must belong to the refreshed unverified queue.
     */
    public boolean verifyById(User signedInUser, int articleId, boolean restrictFollowUpToQueue) {
        boolean saved = saveDecision(signedInUser, articleId);
        if (saved && restrictFollowUpToQueue) {
            offerVerifyAnother(signedInUser, true);
        }
        return saved;
    }

    private boolean saveDecision(User signedInUser, int articleId) {
        try {
            ArticleDetails details = articleService.getArticleDetails(signedInUser, articleId);
            console.print(articleView.render(details));
            console.print("");
            VerificationStatus status = readStatus();
            String note = readNote();
            Verification saved = verificationService.setStatus(signedInUser, articleId, status, note);
            console.print("Article " + articleId + " marked " + saved.status() + ".");
            console.print("");
            return true;
        } catch (InputCancel.CancelledInputException cancelled) {
            InputCancel.printCancelled(console);
            return false;
        } catch (AuthorizationException
                | ValidationException
                | NotFoundException
                | DataAccessException failure) {
            console.print(failure.getMessage());
            console.print("");
            return false;
        }
    }

    private void offerVerifyAnother(User signedInUser, boolean restrictFollowUpToQueue) {
        while (readVerifyAnother()) {
            List<ReviewQueueItem> queue;
            try {
                queue = verificationService.getUnverifiedQueue(signedInUser);
            } catch (AuthorizationException | ValidationException | DataAccessException failure) {
                console.print(failure.getMessage());
                console.print("");
                return;
            }
            if (queue.isEmpty()) {
                console.print(ReviewQueueFlow.EMPTY_MESSAGE);
                console.print("");
                return;
            }
            ReviewQueueFlow.printAlignedQueue(console, queue);
            OptionalInt nextId = readFollowUpId(queue, restrictFollowUpToQueue);
            if (nextId.isEmpty()) {
                return;
            }
            if (!saveDecision(signedInUser, nextId.getAsInt())) {
                return;
            }
        }
    }

    private OptionalInt readFollowUpId(List<ReviewQueueItem> queue, boolean restrictFollowUpToQueue) {
        if (restrictFollowUpToQueue) {
            return ListedIdPrompt.read(
                    console, FOLLOW_UP_ID_PROMPT, ReviewQueueFlow.displayedIds(queue));
        }
        return readArticleId(FOLLOW_UP_ID_PROMPT);
    }

    private boolean readVerifyAnother() {
        while (true) {
            String rawAnswer = console.readLine(VERIFY_ANOTHER_PROMPT);
            if (InputCancel.isCancel(rawAnswer)) {
                return false;
            }
            String answer = rawAnswer.trim().toLowerCase(Locale.ROOT);
            if (answer.equals("y") || answer.equals("yes")) {
                return true;
            }
            if (answer.equals("n") || answer.equals("no")) {
                return false;
            }
            console.print(INVALID_YES_NO);
        }
    }

    private OptionalInt readArticleId(String prompt) {
        while (true) {
            String rawChoice = console.readLine(prompt);
            if (rawChoice == null || rawChoice.isBlank() || InputCancel.isCancel(rawChoice)) {
                if (InputCancel.isCancel(rawChoice)) {
                    InputCancel.printCancelled(console);
                }
                return OptionalInt.empty();
            }
            try {
                return OptionalInt.of(Integer.parseInt(rawChoice.trim()));
            } catch (NumberFormatException invalidNumber) {
                console.print(ConsoleIO.ENTER_A_NUMBER_MESSAGE);
            }
        }
    }

    private VerificationStatus readStatus() {
        console.print(VERIFIED_OPTION);
        console.print(UNVERIFIED_OPTION);
        while (true) {
            String rawChoice = console.readLine(STATUS_PROMPT);
            abortIfCancelled(rawChoice);
            Integer selection = parseInteger(rawChoice);
            if (selection == null) {
                console.print(ConsoleIO.ENTER_A_NUMBER_MESSAGE);
                continue;
            }
            if (selection == VERIFIED_SELECTION) {
                return VerificationStatus.VERIFIED;
            }
            if (selection == UNVERIFIED_SELECTION) {
                return VerificationStatus.UNVERIFIED;
            }
            console.print(INVALID_OPTION);
        }
    }

    private String readNote() {
        String note = console.readOptional(NOTE_PROMPT);
        abortIfCancelled(note);
        return note;
    }

    private static void abortIfCancelled(String value) {
        if (InputCancel.isCancel(value)) {
            throw InputCancel.cancelled();
        }
    }

    private static Integer parseInteger(String rawChoice) {
        try {
            return Integer.valueOf(rawChoice.trim());
        } catch (NumberFormatException invalidNumber) {
            return null;
        }
    }
}
