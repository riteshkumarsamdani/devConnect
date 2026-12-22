package com.devconnect.repository.memory;

import com.devconnect.domain.Article;
import com.devconnect.domain.Encounter;
import com.devconnect.dto.ArticleSummary;
import com.devconnect.exception.DuplicateException;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.EncounterRepository;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

public final class InMemoryEncounterRepository implements EncounterRepository {

    private final InMemoryStore store;

    public InMemoryEncounterRepository() {
        this(new InMemoryStore());
    }

    public InMemoryEncounterRepository(InMemoryStore store) {
        this.store = Objects.requireNonNull(store, "store");
    }

    @Override
    public boolean addIfAbsent(Encounter encounter) {
        Encounter incoming = requireEncounter(encounter);
        if (alreadyRecorded(incoming)) {
            return false;
        }
        if (incoming.id() > 0 && store.encounters.containsKey(incoming.id())) {
            throw new DuplicateException("Encounter id " + incoming.id() + " is already in use.");
        }
        Encounter saved = new Encounter(
                store.encounterIds.assign(incoming.id()),
                incoming.articleId(),
                incoming.user(),
                incoming.encounteredOn());
        store.encounters.put(saved.id(), saved);
        return true;
    }

    @Override
    public int countFor(int articleId) {
        return MemoryArticles.encounterCount(store, articleId);
    }

    @Override
    public List<ArticleSummary> frequentProblems() {
        return frequentProblemsMatching(article -> true);
    }

    @Override
    public List<ArticleSummary> frequentProblemsInCategory(int categoryId) {
        return frequentProblemsMatching(article -> article.category().id() == categoryId);
    }

    private List<ArticleSummary> frequentProblemsMatching(Predicate<Article> categoryMatch) {
        return store.articles.values().stream()
                .filter(categoryMatch)
                .filter(article -> countFor(article.id()) >= 1)
                .sorted(frequentOrder())
                .map(article -> MemoryArticles.summaryOf(article, store))
                .toList();
    }

    private boolean alreadyRecorded(Encounter encounter) {
        return store.encounters.values().stream()
                .anyMatch(existing -> existing.articleId() == encounter.articleId()
                        && existing.user().id() == encounter.user().id()
                        && existing.encounteredOn().equals(encounter.encounteredOn()));
    }

    private Comparator<Article> frequentOrder() {
        return Comparator.comparingInt((Article article) -> countFor(article.id()))
                .reversed()
                .thenComparing(Article::title, String.CASE_INSENSITIVE_ORDER);
    }

    private static Encounter requireEncounter(Encounter encounter) {
        if (encounter == null) {
            throw new ValidationException("Encounter is required.");
        }
        return encounter;
    }
}
