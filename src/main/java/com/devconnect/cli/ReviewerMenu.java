package com.devconnect.cli;

import com.devconnect.domain.User;
import com.devconnect.service.AuthService;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Signed-in menu for reviewers. Inherits every developer operation and exposes the review queue
 * and article verification.
 */
public final class ReviewerMenu extends DeveloperMenu {

    static final String TITLE = "Reviewer menu";
    static final String REVIEW_QUEUE_LABEL = "Review unverified articles";
    static final String VERIFY_ARTICLE_LABEL = "Verify article";

    private final ReviewQueueFlow reviewQueueFlow;
    private final VerifyArticleFlow verifyArticleFlow;

    public ReviewerMenu(
            ConsoleIO console,
            AuthService authService,
            User signedInUser,
            SearchFlow searchFlow,
            CreateArticleFlow createArticleFlow,
            OpenArticleFlow openArticleFlow,
            ReviewQueueFlow reviewQueueFlow,
            VerifyArticleFlow verifyArticleFlow) {
        super(console, authService, signedInUser, searchFlow, createArticleFlow, openArticleFlow);
        this.reviewQueueFlow = Objects.requireNonNull(reviewQueueFlow, "reviewQueueFlow");
        this.verifyArticleFlow = Objects.requireNonNull(verifyArticleFlow, "verifyArticleFlow");
    }

    @Override
    protected String title() {
        return TITLE;
    }

    @Override
    protected List<MenuOption> options() {
        List<MenuOption> options = new ArrayList<>(authoringOptions());
        options.add(new MenuOption(REVIEW_QUEUE_LABEL, this::openReviewQueue));
        options.add(new MenuOption(VERIFY_ARTICLE_LABEL, this::verifyArticle));
        options.add(signOutOption());
        return options;
    }

    private boolean openReviewQueue() {
        reviewQueueFlow.run(signedInUser());
        return true;
    }

    private boolean verifyArticle() {
        verifyArticleFlow.run(signedInUser());
        return true;
    }
}
