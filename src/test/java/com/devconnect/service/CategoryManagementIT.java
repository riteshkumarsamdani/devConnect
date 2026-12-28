package com.devconnect.service;

import java.time.Clock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.Category;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.dto.ArticleDetails;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DuplicateException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.DatabaseInitializer;
import com.devconnect.infra.JdbcTransactionManager;
import com.devconnect.repository.sqlite.SqliteArticleRepository;
import com.devconnect.repository.sqlite.SqliteArticleVersionRepository;
import com.devconnect.repository.sqlite.SqliteCategoryRepository;
import com.devconnect.repository.sqlite.SqliteContributorRepository;
import com.devconnect.repository.sqlite.SqliteTagRepository;
import com.devconnect.repository.sqlite.SqliteUserRepository;
import com.devconnect.repository.sqlite.SqliteEncounterRepository;
import com.devconnect.repository.sqlite.SqliteRatingRepository;
import com.devconnect.repository.sqlite.SqliteVerificationRepository;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CategoryManagementIT {

    private static final String SENTINEL_HASH = "secret-hash-value";

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private SqliteCategoryRepository categories;
    private CategoryService categoryService;
    private ArticleService articleService;
    private User admin;
    private User reviewer;
    private User developer;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("category-management-it.db"));
        new DatabaseInitializer(connectionProvider).initialize();
        SqliteUserRepository users = new SqliteUserRepository(connectionProvider);
        categories = new SqliteCategoryRepository(connectionProvider);
        SqliteTagRepository tags = new SqliteTagRepository(connectionProvider);
        SqliteArticleRepository articles = new SqliteArticleRepository(connectionProvider);
        SqliteArticleVersionRepository articleVersions = new SqliteArticleVersionRepository(connectionProvider);
        JdbcTransactionManager transactionManager = new JdbcTransactionManager(connectionProvider);
        AccessPolicy accessPolicy = new AccessPolicy();
        categoryService = new CategoryService(accessPolicy, categories);
        articleService = new ArticleService(
                accessPolicy,
                new ArticleValidator(categories),
                articles,
                tags,
                categories,
                articleVersions,
                new SqliteVerificationRepository(connectionProvider),
                new SqliteRatingRepository(connectionProvider),
                new SqliteEncounterRepository(connectionProvider),
                transactionManager,
                new ArticleRevisionWriter(
                        articles,
                        articleVersions,
                        new SqliteContributorRepository(connectionProvider, Clock.systemUTC()),
                        transactionManager, Clock.systemUTC()), Clock.systemUTC());
        admin = users.save(unsavedUser("Ada Admin", "admin", Role.ADMIN));
        reviewer = users.save(unsavedUser("Rita Reviewer", "rita", Role.REVIEWER));
        developer = users.save(unsavedUser("Alice Dev", "alice", Role.DEVELOPER));
    }

    @AfterEach
    void tearDown() {
        connectionProvider.close();
    }

    @Test
    void reviewerAddsTrimmedCategoryAndItAppearsInCategoryList() {
        Category saved = categoryService.addCategory(reviewer, " Rust ");

        List<String> names = categories.findAll().stream().map(Category::name).toList();
        assertEquals("Rust", saved.name());
        assertTrue(names.contains("Rust"));
        assertEquals(names.stream().sorted(String.CASE_INSENSITIVE_ORDER).toList(), names);
    }

    @Test
    void adminRenamesCategoryAndExistingArticleShowsNewName() {
        Category buildAndTooling = categories.findByName("Build & Tooling").orElseThrow();
        Article article = articleService.createArticle(
                developer, ArticleCreationFixtures.completeDraft(buildAndTooling.id()));

        categoryService.renameCategory(admin, buildAndTooling.id(), "Build and Tooling");
        ArticleDetails details = articleService.getArticleDetails(developer, article.id());
        List<String> names = categoryService.listCategories(admin).stream().map(Category::name).toList();

        assertEquals("Build and Tooling", details.article().category().name());
        assertTrue(names.contains("Build and Tooling"));
        assertFalse(names.contains("Build & Tooling"));
    }

    @Test
    void duplicateAddAndRenameAreRefusedWithExactMessageAgainstSqlite() {
        Category sql = categories.findByName("SQL").orElseThrow();

        DuplicateException addFailure = assertThrows(
                DuplicateException.class, () -> categoryService.addCategory(reviewer, "sql"));
        DuplicateException renameFailure = assertThrows(
                DuplicateException.class, () -> categoryService.renameCategory(admin, sql.id(), "java"));

        assertEquals("Category already exists", addFailure.getMessage());
        assertEquals("Category already exists", renameFailure.getMessage());
        assertEquals("SQL", categories.findById(sql.id()).orElseThrow().name());
    }

    @Test
    void caseOnlyRenameUpdatesSpellingAgainstSqlite() {
        Category sql = categories.findByName("SQL").orElseThrow();

        Category renamed = categoryService.renameCategory(admin, sql.id(), "Sql");

        assertEquals(sql.id(), renamed.id());
        assertEquals("Sql", renamed.name());
        assertEquals("Sql", categories.findById(sql.id()).orElseThrow().name());
    }

    @Test
    void roleMatrixEnforcedAgainstSqlite() {
        Category sql = categories.findByName("SQL").orElseThrow();

        AuthorizationException listFailure = assertThrows(
                AuthorizationException.class, () -> categoryService.listCategories(developer));
        AuthorizationException addFailure = assertThrows(
                AuthorizationException.class, () -> categoryService.addCategory(developer, "Rust"));
        AuthorizationException developerRenameFailure = assertThrows(
                AuthorizationException.class, () -> categoryService.renameCategory(developer, sql.id(), "Sql"));
        AuthorizationException reviewerRenameFailure = assertThrows(
                AuthorizationException.class, () -> categoryService.renameCategory(reviewer, sql.id(), "Sql"));

        assertEquals("Reviewer or admin permission is required.", listFailure.getMessage());
        assertEquals("Reviewer or admin permission is required.", addFailure.getMessage());
        assertEquals("Admin permission is required.", developerRenameFailure.getMessage());
        assertEquals("Admin permission is required.", reviewerRenameFailure.getMessage());
        assertEquals("SQL", categories.findById(sql.id()).orElseThrow().name());
    }

    private static User unsavedUser(String fullName, String username, Role role) {
        return new User(0, fullName, username, username + "@devconnect.local", SENTINEL_HASH, role, true);
    }
}
