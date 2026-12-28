package com.devconnect.repository.memory;

import com.devconnect.domain.Article;
import com.devconnect.domain.CodeSnippet;
import com.devconnect.domain.Solution;
import com.devconnect.domain.Tag;
import com.devconnect.domain.User;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.AdminArticleItem;
import com.devconnect.dto.AuthoredArticleItem;
import com.devconnect.dto.ReviewQueueItem;
import com.devconnect.exception.DuplicateException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.ArticleRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class InMemoryArticleRepository implements ArticleRepository {

    private final InMemoryStore store;

    public InMemoryArticleRepository() {
        this(new InMemoryStore());
    }

    public InMemoryArticleRepository(InMemoryStore store) {
        this.store = Objects.requireNonNull(store, "store");
    }

    @Override
    public int insert(Article article) {
        Article incoming = requireArticle(article);
        if (incoming.id() > 0 && store.articles.containsKey(incoming.id())) {
            throw new DuplicateException("Article id " + incoming.id() + " is already in use.");
        }
        int articleId = store.articleIds.assign(incoming.id());
        Article stored = MemoryArticles.identifiedCopy(incoming, store, articleId);
        store.articles.put(articleId, stored);
        recordContributors(articleId, incoming);
        return articleId;
    }

    @Override
    public Optional<Article> findById(int articleId) {
        Article stored = store.articles.get(articleId);
        if (stored == null) {
            return Optional.empty();
        }
        return Optional.of(MemoryArticles.loadedCopy(stored, store));
    }

    @Override
    public void updateContent(Article article) {
        Article incoming = requireArticle(article);
        Article stored = requireExisting(incoming.id());
        Article updated = new Article(
                stored.id(),
                incoming.title(),
                stored.category(),
                incoming.problemDescription(),
                incoming.environment(),
                incoming.rootCause(),
                incoming.troubleshootingSteps(),
                incoming.status(),
                stored.author(),
                incoming.currentVersion(),
                stored.createdAt(),
                incoming.updatedAt(),
                stored.solutions(),
                stored.tags(),
                MemoryArticles.contributorsOf(stored.id(), store));
        store.articles.put(stored.id(), updated);
    }

    @Override
    public Solution addSolution(int articleId, Solution solution) {
        Article stored = requireExisting(articleId);
        Solution saved = MemoryArticles.identifiedSolution(requireSolution(solution), store);
        List<Solution> solutions = new ArrayList<>(stored.solutions());
        solutions.add(saved);
        store.articles.put(articleId, MemoryArticles.copy(
                stored, stored.id(), solutions, stored.tags(), MemoryArticles.contributorsOf(articleId, store)));
        return saved;
    }

    @Override
    public CodeSnippet addSnippet(int solutionId, CodeSnippet snippet) {
        Article stored = requireArticleOwning(solutionId);
        CodeSnippet saved = MemoryArticles.identifiedSnippet(requireSnippet(snippet), store);
        List<Solution> solutions = new ArrayList<>();
        for (Solution solution : stored.solutions()) {
            if (solution.id() == solutionId) {
                List<CodeSnippet> snippets = new ArrayList<>(solution.snippets());
                snippets.add(saved);
                solutions.add(new Solution(
                        solution.id(),
                        solution.title(),
                        solution.explanation(),
                        solution.createdBy(),
                        solution.createdAt(),
                        snippets));
            } else {
                solutions.add(solution);
            }
        }
        store.articles.put(stored.id(), MemoryArticles.copy(
                stored, stored.id(), solutions, stored.tags(), MemoryArticles.contributorsOf(stored.id(), store)));
        return saved;
    }

    @Override
    public void updateSolution(Solution solution) {
        Solution incoming = requireSolution(solution);
        Article stored = requireArticleOwning(incoming.id());
        List<Solution> solutions = new ArrayList<>();
        for (Solution existing : stored.solutions()) {
            if (existing.id() == incoming.id()) {
                solutions.add(new Solution(
                        existing.id(),
                        incoming.title(),
                        incoming.explanation(),
                        existing.createdBy(),
                        existing.createdAt(),
                        existing.snippets()));
            } else {
                solutions.add(existing);
            }
        }
        store.articles.put(stored.id(), MemoryArticles.copy(
                stored, stored.id(), solutions, stored.tags(), MemoryArticles.contributorsOf(stored.id(), store)));
    }

    @Override
    public void addTag(int articleId, Tag tag) {
        if (tag == null) {
            throw new ValidationException("Tag is required.");
        }
        Article stored = requireExisting(articleId);
        if (alreadyAttached(stored, tag)) {
            return;
        }
        List<Tag> tags = new ArrayList<>(stored.tags());
        tags.add(tag);
        store.articles.put(articleId, MemoryArticles.copy(
                stored, stored.id(), stored.solutions(), tags, MemoryArticles.contributorsOf(articleId, store)));
    }

    @Override
    public List<AuthoredArticleItem> findByAuthor(int authorId) {
        return store.articles.values().stream()
                .filter(article -> article.author().id() == authorId)
                .sorted(Comparator.comparingInt(Article::id))
                .map(InMemoryArticleRepository::authoredArticleItem)
                .toList();
    }

    @Override
    public List<AdminArticleItem> findAll() {
        return store.articles.values().stream()
                .sorted(Comparator.comparingInt(Article::id))
                .map(InMemoryArticleRepository::adminArticleItem)
                .toList();
    }

    @Override
    public List<ReviewQueueItem> findUnverified(int reviewerId) {
        return store.articles.values().stream()
                .filter(article -> article.status() == VerificationStatus.UNVERIFIED)
                .filter(article -> article.author().id() != reviewerId)
                .sorted(Comparator.comparing(Article::updatedAt).thenComparingInt(Article::id))
                .map(InMemoryArticleRepository::reviewQueueItem)
                .toList();
    }

    @Override
    public void updateVerificationStatus(int articleId, VerificationStatus status) {
        VerificationStatus requiredStatus = requireStatus(status);
        Article stored = requireExisting(articleId);
        store.articles.put(articleId, statusCopy(stored, requiredStatus));
    }

    private Article statusCopy(Article stored, VerificationStatus status) {
        return new Article(
                stored.id(),
                stored.title(),
                stored.category(),
                stored.problemDescription(),
                stored.environment(),
                stored.rootCause(),
                stored.troubleshootingSteps(),
                status,
                stored.author(),
                stored.currentVersion(),
                stored.createdAt(),
                stored.updatedAt(),
                stored.solutions(),
                stored.tags(),
                MemoryArticles.contributorsOf(stored.id(), store));
    }

    private static AuthoredArticleItem authoredArticleItem(Article article) {
        return new AuthoredArticleItem(
                article.id(),
                article.title(),
                article.category().name(),
                article.status(),
                article.currentVersion());
    }

    private static AdminArticleItem adminArticleItem(Article article) {
        return new AdminArticleItem(
                article.id(),
                article.title(),
                article.category().name(),
                article.status(),
                article.author().fullName(),
                article.currentVersion());
    }

    private static ReviewQueueItem reviewQueueItem(Article article) {
        return new ReviewQueueItem(
                article.id(),
                article.title(),
                article.category().name(),
                article.author().fullName(),
                article.currentVersion(),
                article.updatedAt());
    }

    private void recordContributors(int articleId, Article article) {
        LinkedHashSet<Integer> contributorIds = store.contributorIdsByArticle
                .computeIfAbsent(articleId, ignored -> new LinkedHashSet<>());
        for (User contributor : article.contributors()) {
            if (contributor.id() > 0) {
                contributorIds.add(contributor.id());
            }
        }
    }

    private Article requireExisting(int articleId) {
        Article stored = store.articles.get(articleId);
        if (stored == null) {
            throw new NotFoundException("Article " + articleId + " was not found.");
        }
        return stored;
    }

    private Article requireArticleOwning(int solutionId) {
        return store.articles.values().stream()
                .filter(article -> article.solutions().stream().anyMatch(solution -> solution.id() == solutionId))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("Solution " + solutionId + " was not found."));
    }

    private static boolean alreadyAttached(Article stored, Tag tag) {
        String normalized = Tag.normalize(tag.name());
        return stored.tags().stream().anyMatch(existing -> Tag.normalize(existing.name()).equals(normalized));
    }

    private static Article requireArticle(Article article) {
        if (article == null) {
            throw new ValidationException("Article is required.");
        }
        return article;
    }

    private static Solution requireSolution(Solution solution) {
        if (solution == null) {
            throw new ValidationException("Solution is required.");
        }
        return solution;
    }

    private static CodeSnippet requireSnippet(CodeSnippet snippet) {
        if (snippet == null) {
            throw new ValidationException("Code snippet is required.");
        }
        return snippet;
    }

    private static VerificationStatus requireStatus(VerificationStatus status) {
        if (status == null) {
            throw new ValidationException("Verification status is required.");
        }
        return status;
    }
}
