package com.devconnect.cli;

import com.devconnect.domain.User;
import com.devconnect.dto.ReviewQueueItem;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.ValidationException;
import com.devconnect.service.VerificationService;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;

/**
 * Prints the unverified article queue for a reviewer and returns to the caller menu.
 */
public final class ReviewQueueFlow {

    static final String HEADING = "Review queue";
    static final String EMPTY_MESSAGE = "No articles are waiting for review";
    static final String TABLE_HEADER = "ID | Title | Technology | Author | Version | Updated";
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final ConsoleIO console;
    private final VerificationService verificationService;

    public ReviewQueueFlow(ConsoleIO console, VerificationService verificationService) {
        this.console = Objects.requireNonNull(console, "console");
        this.verificationService = Objects.requireNonNull(verificationService, "verificationService");
    }

    public void run(User signedInUser) {
        try {
            List<ReviewQueueItem> queue = verificationService.getUnverifiedQueue(signedInUser);
            printQueue(queue);
        } catch (AuthorizationException | ValidationException | DataAccessException failure) {
            console.print(failure.getMessage());
            console.print("");
        }
    }

    private void printQueue(List<ReviewQueueItem> queue) {
        if (queue.isEmpty()) {
            console.print(EMPTY_MESSAGE);
            console.print("");
            return;
        }
        console.print(HEADING);
        console.print(TABLE_HEADER);
        for (ReviewQueueItem item : queue) {
            console.print(formatRow(item));
        }
        console.print("");
    }

    private static String formatRow(ReviewQueueItem item) {
        return item.id()
                + " | "
                + item.title()
                + " | "
                + item.technology()
                + " | "
                + item.authorName()
                + " | v"
                + item.version()
                + " | "
                + TIMESTAMP.format(item.updatedAt());
    }
}
