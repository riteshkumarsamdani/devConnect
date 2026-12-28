package com.devconnect.service;

import com.devconnect.domain.Category;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.dto.ArticleDraft;
import com.devconnect.dto.SnippetDraft;
import com.devconnect.dto.SolutionDraft;
import com.devconnect.repository.memory.ImmediateTransactionManager;
import com.devconnect.repository.memory.InMemoryArticleRepository;
import com.devconnect.repository.memory.InMemoryArticleVersionRepository;
import com.devconnect.repository.memory.InMemoryCategoryRepository;
import com.devconnect.repository.memory.InMemoryContributorRepository;
import com.devconnect.repository.memory.InMemoryEncounterRepository;
import com.devconnect.repository.memory.InMemoryRatingRepository;
import com.devconnect.repository.memory.InMemoryStore;
import com.devconnect.repository.memory.InMemoryTagRepository;
import com.devconnect.repository.memory.InMemoryUserRepository;
import com.devconnect.repository.memory.InMemoryVerificationRepository;
import java.time.Clock;
import java.util.List;

public final class ArticleCreationFixtures {

    private ArticleCreationFixtures() {
    }

    public static User user(int id, String username, Role role) {
        return new User(
                id,
                username + " Example",
                username,
                username + "@devconnect.local",
                "stored-hash-" + username,
                role,
                true);
    }

    public static ArticleDraft completeDraft(int categoryId) {
        return completeDraft(categoryId, List.of("deadlock"), List.of(solutionWithoutSnippets()));
    }

    public static ArticleDraft completeDraft(int categoryId, List<String> tags, List<SolutionDraft> solutions) {
        return new ArticleDraft(
                "Nightly batch deadlock",
                categoryId,
                "Two updates wait on each other.",
                "PostgreSQL 16",
                "Lock order differs between jobs.",
                "Lock the parent row first.",
                tags,
                solutions);
    }

    public static SolutionDraft solutionWithoutSnippets() {
        return new SolutionDraft(
                "Lock tables in a fixed order",
                "Acquire locks from parent to child.",
                List.of());
    }

    public static SolutionDraft solutionWithSnippets(SnippetDraft... snippets) {
        return new SolutionDraft(
                "Lock tables in a fixed order",
                "Acquire locks from parent to child.",
                List.of(snippets));
    }

    public static SnippetDraft snippet(String language, String codeText) {
        return new SnippetDraft(language, codeText, "Lock parent first.");
    }

    public static WiredArticles wiredArticles() {
        return new WiredArticles();
    }

    public static final class WiredArticles {

        private final InMemoryStore store = new InMemoryStore();
        public final InMemoryUserRepository users = new InMemoryUserRepository(store);
        public final InMemoryCategoryRepository categories = new InMemoryCategoryRepository(store);
        public final InMemoryTagRepository tags = new InMemoryTagRepository(store);
        public final InMemoryArticleRepository articles = new InMemoryArticleRepository(store);
        public final InMemoryArticleVersionRepository articleVersions =
                new InMemoryArticleVersionRepository(store);
        public final InMemoryContributorRepository contributors = new InMemoryContributorRepository(store);
        public final InMemoryVerificationRepository verifications = new InMemoryVerificationRepository(store);
        public final InMemoryRatingRepository ratings = new InMemoryRatingRepository(store);
        public final InMemoryEncounterRepository encounters = new InMemoryEncounterRepository(store);
        public final ArticleValidator validator = new ArticleValidator(categories);
        public final ImmediateTransactionManager transactions = new ImmediateTransactionManager();
        public final ArticleRevisionWriter revisionWriter =
                new ArticleRevisionWriter(articles, articleVersions, contributors, transactions, Clock.systemUTC());
        public final ArticleService service = new ArticleService(
                new AccessPolicy(),
                validator,
                articles,
                tags,
                categories,
                articleVersions,
                verifications,
                ratings,
                encounters,
                transactions,
                revisionWriter, Clock.systemUTC());
        public final RatingService ratingService = new RatingService(new AccessPolicy(), articles, ratings, Clock.systemUTC());
        public final EncounterService encounterService =
                new EncounterService(new AccessPolicy(), articles, encounters, Clock.systemDefaultZone());
        public final Category sql;

        private WiredArticles() {
            sql = categories.save(new Category(0, "SQL"));
        }
    }
}
