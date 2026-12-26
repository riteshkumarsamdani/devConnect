package com.devconnect.cli;

import com.devconnect.domain.User;
import com.devconnect.service.AuthService;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Signed-in menu for reviewers. Inherits every developer operation and exposes the review queue.
 */
public final class ReviewerMenu extends DeveloperMenu {

    static final String TITLE = "Reviewer menu";
    static final String REVIEW_QUEUE_LABEL = "Review unverified articles";

    private final ReviewQueueFlow reviewQueueFlow;

    public ReviewerMenu(
            ConsoleIO console,
            AuthService authService,
            User signedInUser,
            SearchFlow searchFlow,
            CreateArticleFlow createArticleFlow,
            OpenArticleFlow openArticleFlow,
            ReviewQueueFlow reviewQueueFlow) {
        super(console, authService, signedInUser, searchFlow, createArticleFlow, openArticleFlow);
        this.reviewQueueFlow = Objects.requireNonNull(reviewQueueFlow, "reviewQueueFlow");
    }

    @Override
    protected String title() {
        return TITLE;
    }

    @Override
    protected List<MenuOption> options() {
        List<MenuOption> options = new ArrayList<>(authoringOptions());
        options.add(new MenuOption(REVIEW_QUEUE_LABEL, this::openReviewQueue));
        options.add(signOutOption());
        return options;
    }

    private boolean openReviewQueue() {
        reviewQueueFlow.run(signedInUser());
        return true;
    }
}
