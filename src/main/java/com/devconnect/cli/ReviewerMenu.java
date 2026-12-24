package com.devconnect.cli;

import com.devconnect.domain.User;
import com.devconnect.service.AuthService;

/**
 * Signed-in menu for reviewers. Inherits every developer operation and adds reviewer work
 * when those stories are delivered.
 */
public final class ReviewerMenu extends DeveloperMenu {

    static final String TITLE = "Reviewer menu";

    public ReviewerMenu(
            ConsoleIO console,
            AuthService authService,
            User signedInUser,
            SearchFlow searchFlow,
            CreateArticleFlow createArticleFlow,
            OpenArticleFlow openArticleFlow) {
        super(console, authService, signedInUser, searchFlow, createArticleFlow, openArticleFlow);
    }

    @Override
    protected String title() {
        return TITLE;
    }
}
