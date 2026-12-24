package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.CodeSnippet;
import com.devconnect.domain.Role;
import com.devconnect.domain.Solution;
import com.devconnect.domain.Tag;
import com.devconnect.domain.User;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.ArticleSummary;
import com.devconnect.dto.ArticleDraft;
import com.devconnect.dto.SnippetDraft;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.ArticleRepository;
import com.devconnect.repository.TagRepository;
import com.devconnect.repository.memory.ImmediateTransactionManager;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ArticleServiceTest {

    private ArticleCreationFixtures.WiredArticles wired;
    private User developer;
    private User reviewer;
    private User admin;

    @BeforeEach
    void setUp() {
        wired = ArticleCreationFixtures.wiredArticles();
        developer = ArticleCreationFixtures.user(1, "alice", Role.DEVELOPER);
        reviewer = ArticleCreationFixtures.user(2, "rita", Role.REVIEWER);
        admin = ArticleCreationFixtures.user(3, "ada", Role.ADMIN);
    }

    @Test
    void developerCanCreateAnUnverifiedVersionOneArticle() {
        Article saved = wired.service.createArticle(
                developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));

        assertEquals(1, saved.id());
        assertEquals(VerificationStatus.UNVERIFIED, saved.status());
        assertEquals(1, saved.currentVersion());
        assertEquals(developer, saved.author());
        assertEquals(1, saved.solutions().size());
        assertTrue(saved.solutions().getFirst().snippets().isEmpty());
    }

    @Test
    void reviewerCanCreateAnArticle() {
        Article saved = wired.service.createArticle(
                reviewer, ArticleCreationFixtures.completeDraft(wired.sql.id()));

        assertEquals(reviewer, saved.author());
        assertEquals(VerificationStatus.UNVERIFIED, saved.status());
    }

    @Test
    void adminIsRejected() {
        AuthorizationException exception = assertThrows(
                AuthorizationException.class,
                () -> wired.service.createArticle(admin, ArticleCreationFixtures.completeDraft(wired.sql.id())));

        assertEquals(AccessPolicy.AUTHOR_PERMISSION_REQUIRED, exception.getMessage());
        assertTrue(wired.articles.findAll().isEmpty());
    }

    @Test
    void nullActorIsRejected() {
        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> wired.service.createArticle(null, ArticleCreationFixtures.completeDraft(wired.sql.id())));

        assertEquals(AccessPolicy.USER_REQUIRED, exception.getMessage());
        assertTrue(wired.articles.findAll().isEmpty());
    }

    @Test
    void failedValidationDoesNotWriteTheArticleOrTags() {
        ArticleDraft draft = ArticleCreationFixtures.completeDraft(
                wired.sql.id(), List.of("deadlock"), List.of());
        ArticleService service = serviceThatFailsIfInsertRuns();

        ValidationException exception =
                assertThrows(ValidationException.class, () -> service.createArticle(developer, draft));

        assertEquals(ArticleValidator.SOLUTION_REQUIRED, exception.getMessage());
        assertTrue(wired.articles.findAll().isEmpty());
    }

    @Test
    void existingTagIsReusedWithoutChangingSpelling() {
        Tag existing = wired.tags.findOrCreate("deadlock");
        ArticleDraft draft = ArticleCreationFixtures.completeDraft(
                wired.sql.id(),
                List.of(" Deadlock "),
                List.of(ArticleCreationFixtures.solutionWithoutSnippets()));

        Article saved = wired.service.createArticle(developer, draft);

        assertEquals(1, saved.tags().size());
        assertEquals(existing.id(), saved.tags().getFirst().id());
        assertEquals("deadlock", saved.tags().getFirst().name());
        assertEquals(existing.id(), wired.tags.findOrCreate("DEADLOCK").id());
    }

    @Test
    void articleCanBeSavedWithTwoSnippets() {
        ArticleDraft draft = ArticleCreationFixtures.completeDraft(
                wired.sql.id(),
                List.of(),
                List.of(ArticleCreationFixtures.solutionWithSnippets(
                        ArticleCreationFixtures.snippet("SQL", "LOCK TABLE parent;"),
                        new SnippetDraft("SQL", "LOCK TABLE child;", "Then lock the child."))));

        Article saved = wired.service.createArticle(developer, draft);
        Solution solution = saved.solutions().getFirst();

        assertEquals(2, solution.snippets().size());
        assertEquals("LOCK TABLE parent;", solution.snippets().getFirst().codeText());
        assertEquals("LOCK TABLE child;", solution.snippets().get(1).codeText());
        assertTrue(solution.snippets().stream().allMatch(snippet -> snippet.id() > 0));
    }

    @Test
    void missingTitleDoesNotWriteAnyArticle() {
        ArticleDraft draft = new ArticleDraft(
                "",
                wired.sql.id(),
                "Two updates wait on each other.",
                "",
                "",
                "Lock the parent row first.",
                List.of("deadlock"),
                List.of(ArticleCreationFixtures.solutionWithoutSnippets()));

        ValidationException exception =
                assertThrows(ValidationException.class, () -> wired.service.createArticle(developer, draft));

        assertEquals(ArticleValidator.TITLE_REQUIRED, exception.getMessage());
        assertTrue(wired.articles.findAll().isEmpty());
    }

    private ArticleService serviceThatFailsIfInsertRuns() {
        return new ArticleService(
                new AccessPolicy(),
                wired.validator,
                new FailOnInsertArticleRepository(wired.articles),
                new FailOnWriteTagRepository(),
                wired.categories,
                new ImmediateTransactionManager());
    }

    private static final class FailOnInsertArticleRepository implements ArticleRepository {

        private final ArticleRepository delegate;

        private FailOnInsertArticleRepository(ArticleRepository delegate) {
            this.delegate = delegate;
        }

        @Override
        public int insert(Article article) {
            throw new AssertionError("The article repository must not be called after failed validation.");
        }

        @Override
        public Optional<Article> findById(int articleId) {
            return delegate.findById(articleId);
        }

        @Override
        public void updateContent(Article article) {
            delegate.updateContent(article);
        }

        @Override
        public Solution addSolution(int articleId, Solution solution) {
            return delegate.addSolution(articleId, solution);
        }

        @Override
        public CodeSnippet addSnippet(int solutionId, CodeSnippet snippet) {
            return delegate.addSnippet(solutionId, snippet);
        }

        @Override
        public void updateSolution(Solution solution) {
            delegate.updateSolution(solution);
        }

        @Override
        public List<ArticleSummary> findByAuthor(int authorId) {
            return delegate.findByAuthor(authorId);
        }

        @Override
        public List<ArticleSummary> findAll() {
            return delegate.findAll();
        }

        @Override
        public List<ArticleSummary> findUnverified() {
            return delegate.findUnverified();
        }
    }

    private static final class FailOnWriteTagRepository implements TagRepository {

        @Override
        public Tag findOrCreate(String tagName) {
            throw new AssertionError("Tags must not be resolved after failed validation.");
        }
    }
}
