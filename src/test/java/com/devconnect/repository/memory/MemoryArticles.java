package com.devconnect.repository.memory;

import com.devconnect.domain.Article;
import com.devconnect.domain.CodeSnippet;
import com.devconnect.domain.Rating;
import com.devconnect.domain.Solution;
import com.devconnect.domain.Tag;
import com.devconnect.domain.User;
import com.devconnect.domain.Encounter;
import com.devconnect.dto.ArticleSummary;
import com.devconnect.dto.RatingSummary;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

final class MemoryArticles {

    private MemoryArticles() {
    }

    static Article identifiedCopy(Article article, InMemoryStore store, int articleId) {
        List<Solution> solutions = new ArrayList<>();
        for (Solution solution : article.solutions()) {
            solutions.add(identifiedSolution(solution, store));
        }
        return copy(article, articleId, solutions, article.tags(), article.contributors());
    }

    static Article loadedCopy(Article stored, InMemoryStore store) {
        return copy(stored, stored.id(), stored.solutions(), stored.tags(), contributorsOf(stored.id(), store));
    }

    static Set<User> contributorsOf(int articleId, InMemoryStore store) {
        Set<User> contributors = new LinkedHashSet<>();
        for (int userId : store.contributorIdsByArticle.getOrDefault(articleId, new LinkedHashSet<>())) {
            User user = store.users.get(userId);
            if (user != null) {
                contributors.add(user);
            }
        }
        return contributors;
    }

    static Article copy(
            Article article,
            int articleId,
            List<Solution> solutions,
            List<Tag> tags,
            Set<User> contributors) {
        return new Article(
                articleId,
                article.title(),
                article.category(),
                article.problemDescription(),
                article.environment(),
                article.rootCause(),
                article.troubleshootingSteps(),
                article.status(),
                article.author(),
                article.currentVersion(),
                article.createdAt(),
                article.updatedAt(),
                solutions,
                tags,
                contributors);
    }

    static Solution identifiedSolution(Solution solution, InMemoryStore store) {
        int solutionId = store.solutionIds.assign(solution.id());
        List<CodeSnippet> snippets = new ArrayList<>();
        for (CodeSnippet snippet : solution.snippets()) {
            snippets.add(identifiedSnippet(snippet, store));
        }
        return new Solution(
                solutionId,
                solution.title(),
                solution.explanation(),
                solution.createdBy(),
                solution.createdAt(),
                snippets);
    }

    static CodeSnippet identifiedSnippet(CodeSnippet snippet, InMemoryStore store) {
        return new CodeSnippet(
                store.snippetIds.assign(snippet.id()),
                snippet.language(),
                snippet.codeText(),
                snippet.explanation());
    }

    static ArticleSummary summaryOf(Article article, InMemoryStore store) {
        RatingSummary ratings = ratingSummary(store, article.id());
        return new ArticleSummary(
                article.id(),
                article.title(),
                article.category().name(),
                article.status(),
                ratings.averageScore().orElse(null),
                ratings.ratingCount(),
                encounterCount(store, article.id()));
    }

    static RatingSummary ratingSummary(InMemoryStore store, int articleId) {
        int count = 0;
        int total = 0;
        for (Rating rating : store.ratings.values()) {
            if (rating.articleId() == articleId) {
                count++;
                total += rating.score();
            }
        }
        if (count == 0) {
            return RatingSummary.none();
        }
        double average = Math.round((total * 10.0) / count) / 10.0;
        return new RatingSummary(Optional.of(average), count);
    }

    static int encounterCount(InMemoryStore store, int articleId) {
        int count = 0;
        for (Encounter encounter : store.encounters.values()) {
            if (encounter.articleId() == articleId) {
                count++;
            }
        }
        return count;
    }

    static boolean containsIgnoreCase(String value, String keyword) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(keyword);
    }
}
