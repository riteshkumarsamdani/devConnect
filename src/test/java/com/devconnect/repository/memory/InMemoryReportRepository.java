package com.devconnect.repository.memory;

import com.devconnect.domain.Article;
import com.devconnect.domain.Category;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.KnowledgeBaseSummary;
import com.devconnect.dto.KnowledgeBaseSummary.CategoryCount;
import com.devconnect.dto.KnowledgeBaseSummary.TopEncounteredArticle;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.ReportRepository;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

public final class InMemoryReportRepository implements ReportRepository {

    private final InMemoryStore store;

    public InMemoryReportRepository() {
        this(new InMemoryStore());
    }

    public InMemoryReportRepository(InMemoryStore store) {
        this.store = Objects.requireNonNull(store, "store");
    }

    @Override
    public KnowledgeBaseSummary summarize(int topLimit) {
        if (topLimit < 1) {
            throw new ValidationException("Top limit must be positive.");
        }
        int totalArticles = store.articles.size();
        int verifiedCount = verifiedCount();
        return new KnowledgeBaseSummary(
                totalArticles,
                verifiedCount,
                totalArticles - verifiedCount,
                countsByCategory(),
                topEncountered(topLimit));
    }

    private int verifiedCount() {
        int verified = 0;
        for (Article article : store.articles.values()) {
            if (article.status() == VerificationStatus.VERIFIED) {
                verified++;
            }
        }
        return verified;
    }

    private List<CategoryCount> countsByCategory() {
        return store.categories.values().stream()
                .sorted(Comparator.comparing(category -> Category.normalizeName(category.name())))
                .map(this::categoryCount)
                .toList();
    }

    private CategoryCount categoryCount(Category category) {
        int articleCount = 0;
        for (Article article : store.articles.values()) {
            if (article.category().id() == category.id()) {
                articleCount++;
            }
        }
        return new CategoryCount(category.name(), articleCount);
    }

    private List<TopEncounteredArticle> topEncountered(int topLimit) {
        return store.articles.values().stream()
                .filter(article -> encounterCount(article) >= 1)
                .sorted(topEncounteredOrder())
                .limit(topLimit)
                .map(this::toTopEncountered)
                .toList();
    }

    private Comparator<Article> topEncounteredOrder() {
        return Comparator.comparingInt(this::encounterCount)
                .reversed()
                .thenComparing(Article::title, String.CASE_INSENSITIVE_ORDER)
                .thenComparingInt(Article::id);
    }

    private TopEncounteredArticle toTopEncountered(Article article) {
        return new TopEncounteredArticle(
                article.id(),
                article.title(),
                technologyName(article),
                encounterCount(article));
    }

    private String technologyName(Article article) {
        Category stored = store.categories.get(article.category().id());
        return stored == null ? article.category().name() : stored.name();
    }

    private int encounterCount(Article article) {
        return MemoryArticles.encounterCount(store, article.id());
    }
}
