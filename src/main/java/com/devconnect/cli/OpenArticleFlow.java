package com.devconnect.cli;

import com.devconnect.domain.User;
import com.devconnect.dto.ArticleDetails;
import com.devconnect.dto.RatingSummary;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.service.ArticleService;
import com.devconnect.service.EncounterService;
import com.devconnect.service.RatingService;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.OptionalInt;

/**
 * Opens one article by id, renders it, and returns to the caller menu.
 */
public final class OpenArticleFlow {

    static final String ARTICLE_ID_PROMPT = "Article ID: ";
    static final String EDIT_LABEL = "Edit article";
    static final String VERSION_HISTORY_LABEL = "Version history";
    static final String RATE_LABEL = "Rate article";
    static final String ENCOUNTER_LABEL = "I encountered this";
    static final String ENCOUNTER_LOGGED_MESSAGE = "Encounter logged for today.";
    static final String ALREADY_LOGGED_MESSAGE = "Already logged today";
    static final String SCORE_PROMPT = "Score (1-5): ";
    static final String INVALID_SCORE_MESSAGE = "Score must be a whole number from 1 to 5";
    private static final String BACK_LABEL = "Back";
    private static final String ACTION_MENU_TITLE = "Article actions";

    private final ConsoleIO console;
    private final ArticleService articleService;
    private final ArticleView articleView;
    private final EditArticleFlow editArticleFlow;
    private final VersionHistoryFlow versionHistoryFlow;
    private final RatingService ratingService;
    private final EncounterService encounterService;

    public OpenArticleFlow(
            ConsoleIO console,
            ArticleService articleService,
            ArticleView articleView,
            EditArticleFlow editArticleFlow,
            VersionHistoryFlow versionHistoryFlow,
            RatingService ratingService,
            EncounterService encounterService) {
        this.console = Objects.requireNonNull(console, "console");
        this.articleService = Objects.requireNonNull(articleService, "articleService");
        this.articleView = Objects.requireNonNull(articleView, "articleView");
        this.editArticleFlow = Objects.requireNonNull(editArticleFlow, "editArticleFlow");
        this.versionHistoryFlow = Objects.requireNonNull(versionHistoryFlow, "versionHistoryFlow");
        this.ratingService = Objects.requireNonNull(ratingService, "ratingService");
        this.encounterService = Objects.requireNonNull(encounterService, "encounterService");
    }

    public void run(User signedInUser) {
        console.print(InputCancel.FLOW_CANCEL_HINT);
        try {
            OptionalInt articleId = readArticleId();
            if (articleId.isEmpty()) {
                return;
            }
            openById(signedInUser, articleId.getAsInt());
        } catch (InputCancel.CancelledInputException cancelled) {
            InputCancel.printCancelled(console);
        }
    }

    private OptionalInt readArticleId() {
        while (true) {
            String rawChoice = ConsolePrompts.readCancellableLine(console, ARTICLE_ID_PROMPT);
            if (rawChoice == null || rawChoice.isBlank()) {
                return OptionalInt.empty();
            }
            OptionalInt parsed = ConsolePrompts.parseInteger(rawChoice);
            if (parsed.isEmpty()) {
                console.print(ConsoleIO.ENTER_A_NUMBER_MESSAGE);
                continue;
            }
            return parsed;
        }
    }

    public void openById(User actor, int articleId) {
        try {
            ArticleDetails details = articleService.getArticleDetails(actor, articleId);
            console.print(articleView.render(details));
            console.print("");
            new ArticleActionMenu(actor, details).show();
        } catch (NotFoundException
                | AuthorizationException
                | ValidationException
                | DataAccessException failure) {
            console.print(failure.getMessage());
            console.print("");
        }
    }

    private final class ArticleActionMenu extends AbstractMenu {

        private final User signedInUser;
        private ArticleDetails currentDetails;

        private ArticleActionMenu(User signedInUser, ArticleDetails currentDetails) {
            super(console);
            this.signedInUser = Objects.requireNonNull(signedInUser, "signedInUser");
            this.currentDetails = Objects.requireNonNull(currentDetails, "currentDetails");
        }

        @Override
        protected String title() {
            return ACTION_MENU_TITLE;
        }

        @Override
        protected List<MenuOption> options() {
            return List.of(
                    new MenuOption(EDIT_LABEL, this::editCurrentArticle),
                    new MenuOption(VERSION_HISTORY_LABEL, this::showVersionHistory),
                    new MenuOption(RATE_LABEL, this::rateCurrentArticle),
                    new MenuOption(ENCOUNTER_LABEL, this::logEncounterForCurrentArticle),
                    new MenuOption(BACK_LABEL, () -> false));
        }

        private boolean editCurrentArticle() {
            boolean saved = editArticleFlow.run(signedInUser, currentDetails.article());
            if (saved) {
                currentDetails = articleService.getArticleDetails(signedInUser, currentDetails.article().id());
                console.print(articleView.render(currentDetails));
                console.print("");
            }
            return true;
        }

        private boolean showVersionHistory() {
            versionHistoryFlow.run(signedInUser, currentDetails.article());
            return true;
        }

        private boolean rateCurrentArticle() {
            try {
                String rawScore = ConsolePrompts.readCancellableOptional(console, SCORE_PROMPT);
                int score;
                try {
                    score = Integer.parseInt(rawScore);
                } catch (NumberFormatException invalidScore) {
                    throw new ValidationException(INVALID_SCORE_MESSAGE);
                }
                RatingSummary summary = ratingService.rate(currentDetails.article().id(), signedInUser, score);
                console.print("Rating saved: " + formatSavedRating(summary));
                currentDetails = articleService.getArticleDetails(signedInUser, currentDetails.article().id());
                console.print(articleView.render(currentDetails));
                console.print("");
            } catch (InputCancel.CancelledInputException cancelled) {
                InputCancel.printCancelled(console);
            } catch (ValidationException
                    | AuthorizationException
                    | NotFoundException
                    | DataAccessException failure) {
                console.print(failure.getMessage());
                console.print("");
            }
            return true;
        }

        private boolean logEncounterForCurrentArticle() {
            try {
                boolean added = encounterService.logEncounter(currentDetails.article().id(), signedInUser);
                if (added) {
                    console.print(ENCOUNTER_LOGGED_MESSAGE);
                    currentDetails = articleService.getArticleDetails(signedInUser, currentDetails.article().id());
                    console.print(articleView.render(currentDetails));
                    console.print("");
                } else {
                    console.print(ALREADY_LOGGED_MESSAGE);
                    console.print("");
                }
            } catch (ValidationException
                    | AuthorizationException
                    | NotFoundException
                    | DataAccessException failure) {
                console.print(failure.getMessage());
                console.print("");
            }
            return true;
        }

        private static String formatSavedRating(RatingSummary summary) {
            String formattedAverage = String.format(Locale.ROOT, "%.1f", summary.averageScore().orElseThrow());
            String unit = summary.ratingCount() == 1 ? "rating" : "ratings";
            return formattedAverage + " (" + summary.ratingCount() + " " + unit + ")";
        }
    }
}
