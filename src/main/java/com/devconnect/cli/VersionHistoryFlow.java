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
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;

/**
 * Lists an article's version history and prints one selected snapshot. History is read-only.
 */
public final class VersionHistoryFlow {

    static final String HEADING = "Version history";
    static final String VERSION_PROMPT = "Version number to view (0 to go back): ";
    private static final List<String> TABLE_COLUMNS = List.of("Version", "Saved at", "Editor", "Change note");
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final int GO_BACK = 0;
    private static final String LIVE_SAVED_AT = "Current";
    private static final String LIVE_EDITOR = "-";
    private static final String LIVE_CHANGE_NOTE = "Latest live version";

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
            console.print(InputCancel.FLOW_CANCEL_HINT);
            promptUntilBack(signedInUser, requiredCurrent, history);
        } catch (InputCancel.CancelledInputException cancelled) {
            InputCancel.printCancelled(console);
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
        List<List<String>> rows = new ArrayList<>();
        for (ArticleVersion version : history) {
            rows.add(historyRow(version));
        }
        if (!hasHistoryRow(history, current.currentVersion())) {
            rows.add(List.of("v" + current.currentVersion(), LIVE_SAVED_AT, LIVE_EDITOR, LIVE_CHANGE_NOTE));
        }
        for (String line : TableFormatter.format(TABLE_COLUMNS, rows)) {
            console.print(line);
        }
    }

    private void promptUntilBack(User signedInUser, Article current, List<ArticleVersion> history) {
        while (true) {
            OptionalInt versionNumber = readVersionNumber();
            if (versionNumber.isEmpty()) {
                console.print(ConsoleIO.ENTER_A_NUMBER_MESSAGE);
                continue;
            }
            if (versionNumber.getAsInt() == GO_BACK) {
                return;
            }
            displaySelectedVersion(signedInUser, current, history, versionNumber.getAsInt());
        }
    }

    private OptionalInt readVersionNumber() {
        String rawChoice = ConsolePrompts.readCancellableLine(console, VERSION_PROMPT);
        return ConsolePrompts.parseInteger(rawChoice);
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

    private static List<String> historyRow(ArticleVersion version) {
        return List.of(
                "v" + version.versionNumber(),
                TIMESTAMP.format(version.savedAt()),
                version.editor().fullName(),
                TableFormatter.truncate(version.changeNote(), TableFormatter.MAX_TEXT_WIDTH));
    }

    private static boolean hasHistoryRow(List<ArticleVersion> history, int versionNumber) {
        return history.stream().anyMatch(version -> version.versionNumber() == versionNumber);
    }
}
