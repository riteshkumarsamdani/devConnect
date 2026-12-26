package com.devconnect.cli;

import com.devconnect.domain.Article;
import com.devconnect.domain.ArticleVersion;
import com.devconnect.domain.User;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.service.ArticleService;
import com.devconnect.service.ArticleSnapshotFormatter;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;

/**
 * Lists an article's version history and prints one selected snapshot. History is read-only.
 */
public final class VersionHistoryFlow {

    static final String HEADING = "Version history";
    static final String TABLE_HEADER = "Version | Saved at | Editor | Change note";
    static final String VERSION_PROMPT = "Version number to view (0 to go back): ";
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final int GO_BACK = 0;

    private final ConsoleIO console;
    private final ArticleService articleService;

    public VersionHistoryFlow(ConsoleIO console, ArticleService articleService) {
        this.console = Objects.requireNonNull(console, "console");
        this.articleService = Objects.requireNonNull(articleService, "articleService");
    }

    public void run(User signedInUser, Article current) {
        Article requiredCurrent = Objects.requireNonNull(current, "current");
        try {
            List<ArticleVersion> history = articleService.listVersions(signedInUser, requiredCurrent.id());
            printHistory(requiredCurrent, history);
            console.print("");
            promptUntilBack(signedInUser, requiredCurrent, history);
        } catch (ValidationException
                | AuthorizationException
                | NotFoundException
                | DataAccessException failure) {
            console.print(failure.getMessage());
            console.print("");
        }
    }

    private void printHistory(Article current, List<ArticleVersion> history) {
        console.print(HEADING);
        console.print(TABLE_HEADER);
        for (ArticleVersion version : history) {
            console.print(historyRow(version));
        }
        if (!hasHistoryRow(history, current.currentVersion())) {
            console.print(
                    "v" + current.currentVersion() + " | (current) | - | Live article");
        }
    }

    private void promptUntilBack(User signedInUser, Article current, List<ArticleVersion> history) {
        while (true) {
            int versionNumber = console.readInt(VERSION_PROMPT);
            if (versionNumber == GO_BACK) {
                return;
            }
            displaySelectedVersion(signedInUser, current, history, versionNumber);
        }
    }

    private void displaySelectedVersion(
            User signedInUser, Article current, List<ArticleVersion> history, int versionNumber) {
        if (versionNumber == current.currentVersion() && !hasHistoryRow(history, versionNumber)) {
            console.print("Version " + versionNumber + " (current)");
            console.print("");
            console.print(ArticleSnapshotFormatter.format(current));
            console.print("");
            return;
        }
        try {
            ArticleVersion selected = articleService.getVersion(signedInUser, current.id(), versionNumber);
            console.print("Version " + selected.versionNumber());
            console.print("Saved at: " + TIMESTAMP.format(selected.savedAt()));
            console.print("Editor: " + selected.editor().fullName());
            console.print("Change note: " + selected.changeNote());
            console.print("");
            console.print(selected.snapshot());
            console.print("");
        } catch (NotFoundException | ValidationException | DataAccessException failure) {
            console.print(failure.getMessage());
            console.print("");
        }
    }

    private static String historyRow(ArticleVersion version) {
        return "v" + version.versionNumber()
                + " | " + TIMESTAMP.format(version.savedAt())
                + " | " + version.editor().fullName()
                + " | " + version.changeNote();
    }

    private static boolean hasHistoryRow(List<ArticleVersion> history, int versionNumber) {
        return history.stream().anyMatch(version -> version.versionNumber() == versionNumber);
    }
}
