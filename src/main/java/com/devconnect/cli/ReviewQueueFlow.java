package com.devconnect.cli;

import com.devconnect.domain.User;
import com.devconnect.dto.ReviewQueueItem;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.ValidationException;
import com.devconnect.service.VerificationService;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.Set;

/**
 * Prints the unverified article queue for a reviewer and returns to the caller menu.
 */
public final class ReviewQueueFlow {

    static final String HEADING = "Review queue";
    static final String EMPTY_MESSAGE = "No articles are waiting for review";
    static final String TABLE_HEADER = "ID | Title | Technology | Author | Version | Updated";
    private static final int MAX_TITLE_WIDTH = 60;
    private static final List<String> TABLE_COLUMNS = List.of(
            "ID", "Title", "Technology", "Author", "Version", "Updated");
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final ConsoleIO console;
    private final VerificationService verificationService;
    private final VerifyArticleFlow verifyArticleFlow;

    public ReviewQueueFlow(
            ConsoleIO console, VerificationService verificationService, VerifyArticleFlow verifyArticleFlow) {
        this.console = Objects.requireNonNull(console, "console");
        this.verificationService = Objects.requireNonNull(verificationService, "verificationService");
        this.verifyArticleFlow = Objects.requireNonNull(verifyArticleFlow, "verifyArticleFlow");
    }

    public void run(User signedInUser) {
        try {
            List<ReviewQueueItem> queue = verificationService.getUnverifiedQueue(signedInUser);
            printQueue(queue);
            verifySelectedArticle(signedInUser, queue);
        } catch (AuthorizationException | ValidationException | DataAccessException failure) {
            console.print(failure.getMessage());
            console.print("");
        }
    }

    private void verifySelectedArticle(User signedInUser, List<ReviewQueueItem> queue) {
        if (queue.isEmpty()) {
            return;
        }
        OptionalInt selectedId = ListedIdPrompt.read(
                console, ListedIdPrompt.VERIFY_ARTICLE_PROMPT, displayedIds(queue));
        if (selectedId.isPresent()) {
            verifyArticleFlow.verifyById(signedInUser, selectedId.getAsInt(), true);
        }
    }

    private void printQueue(List<ReviewQueueItem> queue) {
        if (queue.isEmpty()) {
            console.print(EMPTY_MESSAGE);
            console.print("");
            return;
        }
        printAlignedQueue(console, queue);
    }

    static void printAlignedQueue(ConsoleIO console, List<ReviewQueueItem> queue) {
        console.print(HEADING);
        List<List<String>> rows = new ArrayList<>();
        for (ReviewQueueItem item : queue) {
            rows.add(tableRow(item));
        }
        for (String line : TableFormatter.format(TABLE_COLUMNS, rows)) {
            console.print(line);
        }
        console.print("");
    }

    static Set<Integer> displayedIds(List<ReviewQueueItem> queue) {
        Set<Integer> ids = new LinkedHashSet<>();
        for (ReviewQueueItem item : queue) {
            ids.add(item.id());
        }
        return ids;
    }

    private static List<String> tableRow(ReviewQueueItem item) {
        return List.of(
                String.valueOf(item.id()),
                TableFormatter.truncate(item.title(), MAX_TITLE_WIDTH),
                item.technology(),
                item.authorName(),
                "v" + item.version(),
                TIMESTAMP.format(item.updatedAt()));
    }
}
