package com.devconnect.cli;

import com.devconnect.domain.User;
import com.devconnect.service.AuthService;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Signed-in menu for reviewers. Inherits every developer operation and exposes the review queue,
 * article verification, and category management.
 */
public final class ReviewerMenu extends DeveloperMenu {

    static final String TITLE = "Reviewer menu";
    static final String REVIEW_QUEUE_LABEL = "Review unverified articles";
    static final String VERIFY_ARTICLE_LABEL = "Verify article";
    static final String CATEGORIES_LABEL = "Categories";

    private final ReviewerFlows reviewerFlows;

    public ReviewerMenu(
            ConsoleIO console,
            AuthService authService,
            User signedInUser,
            SearchFlow searchFlow,
            CreateArticleFlow createArticleFlow,
            OpenArticleFlow openArticleFlow,
            MyArticlesFlow myArticlesFlow,
            ReviewerFlows reviewerFlows) {
        super(console, authService, signedInUser, searchFlow, createArticleFlow, openArticleFlow, myArticlesFlow);
        this.reviewerFlows = Objects.requireNonNull(reviewerFlows, "reviewerFlows");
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
        options.add(new MenuOption(CATEGORIES_LABEL, this::openCategories));
        options.add(signOutOption());
        return options;
    }

    private boolean openReviewQueue() {
        reviewerFlows.reviewQueue().run(signedInUser());
        return true;
    }

    private boolean verifyArticle() {
        reviewerFlows.verifyArticle().run(signedInUser());
        return true;
    }

    private boolean openCategories() {
        reviewerFlows.categories().run(signedInUser());
        return true;
    }
}
