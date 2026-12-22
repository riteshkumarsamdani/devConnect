package com.devconnect.repository.memory;

import com.devconnect.domain.Article;
import com.devconnect.domain.CodeSnippet;
import com.devconnect.domain.Solution;
import com.devconnect.domain.Tag;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.ArticleSummary;
import com.devconnect.dto.SearchCriteria;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.SearchRepository;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public final class InMemorySearchRepository implements SearchRepository {

    private final InMemoryStore store;

    public InMemorySearchRepository() {
        this(new InMemoryStore());
    }

    public InMemorySearchRepository(InMemoryStore store) {
        this.store = Objects.requireNonNull(store, "store");
    }

    @Override
    public List<ArticleSummary> search(SearchCriteria criteria) {
        SearchCriteria required = requireCriteria(criteria);
        return store.articles.values().stream()
                .filter(article -> matches(article, required))
                .sorted(Comparator.comparingInt(Article::id))
                .map(article -> MemoryArticles.summaryOf(article, store))
                .toList();
    }

    private boolean matches(Article article, SearchCriteria criteria) {
        return matchesKeyword(article, criteria.keyword())
                && matchesCategory(article, criteria.categoryId())
                && matchesTag(article, criteria.tag())
                && matchesStatus(article, criteria.status());
    }

    private static boolean matchesKeyword(Article article, String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return true;
        }
        String needle = keyword.trim().toLowerCase(Locale.ROOT);
        return MemoryArticles.containsIgnoreCase(article.title(), needle)
                || MemoryArticles.containsIgnoreCase(article.problemDescription(), needle)
                || MemoryArticles.containsIgnoreCase(article.environment(), needle)
                || MemoryArticles.containsIgnoreCase(article.rootCause(), needle)
                || MemoryArticles.containsIgnoreCase(article.troubleshootingSteps(), needle)
                || article.solutions().stream().anyMatch(solution -> matchesSolution(solution, needle))
                || article.tags().stream().anyMatch(tag -> MemoryArticles.containsIgnoreCase(tag.name(), needle));
    }

    private static boolean matchesSolution(Solution solution, String needle) {
        return MemoryArticles.containsIgnoreCase(solution.title(), needle)
                || MemoryArticles.containsIgnoreCase(solution.explanation(), needle)
                || solution.snippets().stream().anyMatch(snippet -> matchesSnippet(snippet, needle));
    }

    private static boolean matchesSnippet(CodeSnippet snippet, String needle) {
        return MemoryArticles.containsIgnoreCase(snippet.language(), needle)
                || MemoryArticles.containsIgnoreCase(snippet.codeText(), needle)
                || MemoryArticles.containsIgnoreCase(snippet.explanation(), needle);
    }

    private static boolean matchesCategory(Article article, Integer categoryId) {
        return categoryId == null || article.category().id() == categoryId;
    }

    private static boolean matchesTag(Article article, String tag) {
        if (tag == null || tag.isBlank()) {
            return true;
        }
        String lookup = Tag.normalize(tag);
        return article.tags().stream().anyMatch(existing -> Tag.normalize(existing.name()).equals(lookup));
    }

    private static boolean matchesStatus(Article article, VerificationStatus status) {
        return status == null || article.status() == status;
    }

    private static SearchCriteria requireCriteria(SearchCriteria criteria) {
        if (criteria == null) {
            throw new ValidationException("Search criteria is required.");
        }
        return criteria;
    }
}
