package com.devconnect.cli;

import java.util.Objects;

/**
 * Authoring CLI collaborators passed into developer and reviewer menus.
 */
public record AuthoringFlows(
        SearchFlow search,
        CreateArticleFlow createArticle,
        OpenArticleFlow openArticle,
        MyArticlesFlow myArticles,
        FrequentProblemsFlow frequentProblems) {

    public AuthoringFlows {
        Objects.requireNonNull(search, "search");
        Objects.requireNonNull(createArticle, "createArticle");
        Objects.requireNonNull(openArticle, "openArticle");
        Objects.requireNonNull(myArticles, "myArticles");
        Objects.requireNonNull(frequentProblems, "frequentProblems");
    }
}
