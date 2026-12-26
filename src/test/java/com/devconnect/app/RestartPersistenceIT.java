package com.devconnect.app;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.devconnect.domain.Article;
import com.devconnect.domain.Category;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.dto.ArticleDetails;
import com.devconnect.dto.ArticleDraft;
import com.devconnect.dto.RegistrationRequest;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.service.ArticleCreationFixtures;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RestartPersistenceIT {

    private static final String PASSWORD = "correct-horse";
    private static final String USERNAME = "alice";
    private static final String FULL_NAME = "Alice Developer";
    private static final String EMAIL = "alice@devconnect.local";
    private static final int SEEDED_CATEGORY_COUNT = 8;

    @TempDir
    Path tempDirectory;

    @Test
    void registeredUserAndCreatedArticlePersistAcrossRestart() {
        Path databaseFile = tempDirectory.resolve("restart-persistence.db");
        int articleId;
        ArticleDraft draft;

        try (AppContext firstSession = new AppContext(new ConnectionProvider(databaseFile))) {
            firstSession.initialize();
            firstSession.authService().register(registrationRequest());
            User alice = firstSession.authService().login(USERNAME, PASSWORD.toCharArray());
            Category sql = firstSession.categories().findByName("SQL").orElseThrow();
            draft = ArticleCreationFixtures.completeDraft(
                    sql.id(),
                    List.of("locking"),
                    List.of(ArticleCreationFixtures.solutionWithSnippets(
                            ArticleCreationFixtures.snippet("SQL", "LOCK TABLE parent;"))));
            Article saved = firstSession.articleService().createArticle(alice, draft);
            articleId = saved.id();
        }

        try (AppContext secondSession = new AppContext(new ConnectionProvider(databaseFile))) {
            secondSession.initialize();
            User alice = secondSession.authService().login(USERNAME, PASSWORD.toCharArray());
            ArticleDetails details = secondSession.articleService().getArticleDetails(alice, articleId);
            Article article = details.article();

            assertEquals(USERNAME, alice.username());
            assertEquals(Role.DEVELOPER, alice.role());
            assertEquals(draft.title(), article.title());
            assertEquals(draft.problemDescription(), article.problemDescription());
            assertEquals("SQL", article.category().name());
            assertEquals(1, article.solutions().size());
            assertEquals(draft.solutions().getFirst().title(), article.solutions().getFirst().title());
            assertEquals(draft.solutions().getFirst().explanation(), article.solutions().getFirst().explanation());
            assertEquals(1, article.solutions().getFirst().snippets().size());
            assertEquals("SQL", article.solutions().getFirst().snippets().getFirst().language());
            assertEquals("LOCK TABLE parent;", article.solutions().getFirst().snippets().getFirst().codeText());
            assertEquals(1, article.tags().size());
            assertEquals("locking", article.tags().getFirst().name());
            assertEquals(FULL_NAME, details.authorName());
            assertEquals(1, article.currentVersion());
        }
    }

    @Test
    void closeIsIdempotentAndReopenKeepsSeededCategoriesAndUserCount() {
        Path databaseFile = tempDirectory.resolve("restart-close.db");
        AppContext context = new AppContext(new ConnectionProvider(databaseFile));
        context.initialize();
        context.authService().register(registrationRequest());

        assertDoesNotThrow(context::close);
        assertDoesNotThrow(context::close);

        try (AppContext reopened = new AppContext(new ConnectionProvider(databaseFile))) {
            reopened.initialize();
            assertEquals(SEEDED_CATEGORY_COUNT, reopened.categories().findAll().size());
            assertEquals(1, reopened.users().findAll().size());
        }
    }

    private static RegistrationRequest registrationRequest() {
        return new RegistrationRequest(FULL_NAME, USERNAME, EMAIL, PASSWORD.toCharArray());
    }
}
