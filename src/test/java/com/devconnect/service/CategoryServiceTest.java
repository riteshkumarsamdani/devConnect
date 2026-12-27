package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Category;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DuplicateException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.CategoryRepository;
import com.devconnect.repository.memory.InMemoryCategoryRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CategoryServiceTest {

    private InMemoryCategoryRepository categories;
    private CategoryService categoryService;
    private User reviewer;
    private User admin;
    private User developer;

    @BeforeEach
    void setUp() {
        categories = new InMemoryCategoryRepository();
        categoryService = new CategoryService(new AccessPolicy(), categories);
        reviewer = actor(2, "rita", Role.REVIEWER);
        admin = actor(1, "ada", Role.ADMIN);
        developer = actor(3, "alice", Role.DEVELOPER);
    }

    @Test
    void reviewerListsCategoriesAlphabetically() {
        categories.save(new Category(0, "SQL"));
        categories.save(new Category(0, "aws"));
        categories.save(new Category(0, "Java"));

        List<Category> listed = categoryService.listCategories(reviewer);

        assertEquals(List.of("aws", "Java", "SQL"), listed.stream().map(Category::name).toList());
    }

    @Test
    void adminListsCategoriesAlphabetically() {
        categories.save(new Category(0, "SQL"));
        categories.save(new Category(0, "aws"));
        categories.save(new Category(0, "Java"));

        List<Category> listed = categoryService.listCategories(admin);

        assertEquals(List.of("aws", "Java", "SQL"), listed.stream().map(Category::name).toList());
    }

    @Test
    void developerCanListCategoriesForAuthoring() {
        categories.save(new Category(0, "SQL"));
        categories.save(new Category(0, "Java"));

        List<Category> listed = categoryService.listCategoriesForAuthoring(developer);

        assertEquals(List.of("Java", "SQL"), listed.stream().map(Category::name).toList());
    }

    @Test
    void reviewerCanListCategoriesForAuthoring() {
        categories.save(new Category(0, "SQL"));
        categories.save(new Category(0, "Java"));

        List<Category> listed = categoryService.listCategoriesForAuthoring(reviewer);

        assertEquals(List.of("Java", "SQL"), listed.stream().map(Category::name).toList());
    }

    @Test
    void adminCannotListCategoriesForAuthoring() {
        RejectingCategoryRepository rejectingCategories = new RejectingCategoryRepository();
        CategoryService service = new CategoryService(new AccessPolicy(), rejectingCategories);

        AuthorizationException exception = assertThrows(
                AuthorizationException.class, () -> service.listCategoriesForAuthoring(admin));

        assertEquals(AccessPolicy.AUTHOR_PERMISSION_REQUIRED, exception.getMessage());
        assertEquals(0, rejectingCategories.callCount());
    }

    @Test
    void reviewerAddsTrimmedCategory() {
        Category saved = categoryService.addCategory(reviewer, " Rust ");

        assertEquals("Rust", saved.name());
        assertTrue(categoryService.listCategories(reviewer).stream()
                .anyMatch(category -> "Rust".equals(category.name())));
    }

    @Test
    void adminAddsCategory() {
        Category saved = categoryService.addCategory(admin, "Kotlin");

        assertEquals("Kotlin", saved.name());
        assertTrue(saved.id() > 0);
    }

    @Test
    void addingDuplicateCategoryDifferingByCaseIsRefused() {
        categories.save(new Category(0, "SQL"));

        DuplicateException exception = assertThrows(
                DuplicateException.class, () -> categoryService.addCategory(reviewer, "sql"));

        assertEquals("Category already exists", exception.getMessage());
        assertEquals("SQL", categories.findByName("SQL").orElseThrow().name());
    }

    @Test
    void addingBlankCategoryNameIsRefused() {
        ValidationException exception = assertThrows(
                ValidationException.class, () -> categoryService.addCategory(reviewer, "  "));

        assertEquals("Category name is required.", exception.getMessage());
        assertTrue(categories.findAll().isEmpty());
    }

    @Test
    void adminRenamesCategoryKeepingId() {
        Category saved = categories.save(new Category(0, "Build & Tooling"));

        Category renamed = categoryService.renameCategory(admin, saved.id(), "Build and Tooling");

        assertEquals(saved.id(), renamed.id());
        assertEquals("Build and Tooling", renamed.name());
        assertEquals("Build and Tooling", categories.findById(saved.id()).orElseThrow().name());
        assertTrue(categories.findByName("Build & Tooling").isEmpty());
    }

    @Test
    void adminRenamesCategoryChangingOnlyCase() {
        Category saved = categories.save(new Category(0, "SQL"));

        Category renamed = categoryService.renameCategory(admin, saved.id(), "Sql");

        assertEquals(saved.id(), renamed.id());
        assertEquals("Sql", renamed.name());
        assertEquals("Sql", categories.findById(saved.id()).orElseThrow().name());
    }

    @Test
    void renamingToAnotherExistingCategoryDifferingByCaseIsRefused() {
        categories.save(new Category(0, "Java"));
        Category sql = categories.save(new Category(0, "SQL"));

        DuplicateException exception = assertThrows(
                DuplicateException.class, () -> categoryService.renameCategory(admin, sql.id(), "java"));

        assertEquals("Category already exists", exception.getMessage());
        assertEquals("SQL", categories.findById(sql.id()).orElseThrow().name());
    }

    @Test
    void renamingWithBlankNameIsRefused() {
        Category sql = categories.save(new Category(0, "SQL"));

        ValidationException exception = assertThrows(
                ValidationException.class, () -> categoryService.renameCategory(admin, sql.id(), "  "));

        assertEquals("Category name is required.", exception.getMessage());
        assertEquals("SQL", categories.findById(sql.id()).orElseThrow().name());
    }

    @Test
    void renamingMissingCategoryThrowsNotFound() {
        NotFoundException exception = assertThrows(
                NotFoundException.class, () -> categoryService.renameCategory(admin, 999, "Kotlin"));

        assertEquals("Category 999 was not found.", exception.getMessage());
    }

    @Test
    void reviewerCannotRenameCategoryBeforeAnyRepositoryCall() {
        RejectingCategoryRepository rejectingCategories = new RejectingCategoryRepository();
        CategoryService service = new CategoryService(new AccessPolicy(), rejectingCategories);

        AuthorizationException exception = assertThrows(
                AuthorizationException.class, () -> service.renameCategory(reviewer, 1, "Sql"));

        assertEquals("Admin permission is required.", exception.getMessage());
        assertEquals(0, rejectingCategories.callCount());
    }

    @Test
    void developerCannotListCategoriesBeforeAnyRepositoryCall() {
        RejectingCategoryRepository rejectingCategories = new RejectingCategoryRepository();
        CategoryService service = new CategoryService(new AccessPolicy(), rejectingCategories);

        AuthorizationException exception = assertThrows(
                AuthorizationException.class, () -> service.listCategories(developer));

        assertEquals("Reviewer or admin permission is required.", exception.getMessage());
        assertEquals(0, rejectingCategories.callCount());
    }

    @Test
    void developerCannotAddCategoryBeforeAnyRepositoryCall() {
        RejectingCategoryRepository rejectingCategories = new RejectingCategoryRepository();
        CategoryService service = new CategoryService(new AccessPolicy(), rejectingCategories);

        AuthorizationException exception = assertThrows(
                AuthorizationException.class, () -> service.addCategory(developer, "Rust"));

        assertEquals("Reviewer or admin permission is required.", exception.getMessage());
        assertEquals(0, rejectingCategories.callCount());
    }

    @Test
    void developerCannotRenameCategoryBeforeAnyRepositoryCall() {
        RejectingCategoryRepository rejectingCategories = new RejectingCategoryRepository();
        CategoryService service = new CategoryService(new AccessPolicy(), rejectingCategories);

        AuthorizationException exception = assertThrows(
                AuthorizationException.class, () -> service.renameCategory(developer, 1, "Sql"));

        assertEquals("Admin permission is required.", exception.getMessage());
        assertEquals(0, rejectingCategories.callCount());
    }

    @Test
    void nullActorCannotListCategoriesBeforeAnyRepositoryCall() {
        RejectingCategoryRepository rejectingCategories = new RejectingCategoryRepository();
        CategoryService service = new CategoryService(new AccessPolicy(), rejectingCategories);

        ValidationException exception =
                assertThrows(ValidationException.class, () -> service.listCategories(null));

        assertEquals("User is required.", exception.getMessage());
        assertEquals(0, rejectingCategories.callCount());
    }

    @Test
    void nullActorCannotAddCategoryBeforeAnyRepositoryCall() {
        RejectingCategoryRepository rejectingCategories = new RejectingCategoryRepository();
        CategoryService service = new CategoryService(new AccessPolicy(), rejectingCategories);

        ValidationException exception =
                assertThrows(ValidationException.class, () -> service.addCategory(null, "Rust"));

        assertEquals("User is required.", exception.getMessage());
        assertEquals(0, rejectingCategories.callCount());
    }

    @Test
    void nullActorCannotRenameCategoryBeforeAnyRepositoryCall() {
        RejectingCategoryRepository rejectingCategories = new RejectingCategoryRepository();
        CategoryService service = new CategoryService(new AccessPolicy(), rejectingCategories);

        ValidationException exception =
                assertThrows(ValidationException.class, () -> service.renameCategory(null, 1, "Sql"));

        assertEquals("User is required.", exception.getMessage());
        assertEquals(0, rejectingCategories.callCount());
    }

    private static User actor(int id, String username, Role role) {
        return new User(
                id,
                username + " Example",
                username,
                username + "@devconnect.local",
                "stored-hash",
                role,
                true);
    }

    private static final class RejectingCategoryRepository implements CategoryRepository {

        private int callCount;

        int callCount() {
            return callCount;
        }

        @Override
        public Category save(Category category) {
            callCount++;
            throw new AssertionError("Category repository must not be called.");
        }

        @Override
        public Optional<Category> findById(int categoryId) {
            callCount++;
            throw new AssertionError("Category repository must not be called.");
        }

        @Override
        public Optional<Category> findByName(String name) {
            callCount++;
            throw new AssertionError("Category repository must not be called.");
        }

        @Override
        public List<Category> findAll() {
            callCount++;
            throw new AssertionError("Category repository must not be called.");
        }

        @Override
        public void rename(int categoryId, String newName) {
            callCount++;
            throw new AssertionError("Category repository must not be called.");
        }
    }
}
