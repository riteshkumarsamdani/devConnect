package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Category;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.repository.memory.InMemoryCategoryRepository;
import com.devconnect.service.AccessPolicy;
import com.devconnect.service.CategoryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ManageCategoriesFlowTest {

    private static final String VIEW_OPTION = "1";
    private static final String ADD_OPTION = "2";
    private static final String RENAME_OPTION = "3";
    private static final String BACK_OPTION = "4";

    private InMemoryCategoryRepository categories;
    private CategoryService categoryService;
    private User admin;
    private User reviewer;
    private User developer;

    @BeforeEach
    void setUp() {
        categories = new InMemoryCategoryRepository();
        categoryService = new CategoryService(new AccessPolicy(), categories);
        admin = actor(1, "ada", Role.ADMIN);
        reviewer = actor(2, "rita", Role.REVIEWER);
        developer = actor(3, "alice", Role.DEVELOPER);
    }

    @Test
    void displaysViewAddRenameAndBackOptionsWithNoDelete() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(BACK_OPTION);
        ManageCategoriesFlow flow = new ManageCategoriesFlow(console, categoryService);

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("1. " + ManageCategoriesFlow.VIEW_LABEL));
        assertTrue(printed.contains("2. " + ManageCategoriesFlow.ADD_LABEL));
        assertTrue(printed.contains("3. " + ManageCategoriesFlow.RENAME_LABEL));
        assertTrue(printed.contains("4. " + ManageCategoriesFlow.BACK_LABEL));
        assertFalse(printed.contains("Delete"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void addsCategorySuccessfully() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(ADD_OPTION, "Kotlin", BACK_OPTION);
        ManageCategoriesFlow flow = new ManageCategoriesFlow(console, categoryService);

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Category added: Kotlin."));
        assertEquals("Kotlin", categories.findByName("Kotlin").orElseThrow().name());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void renamesCategoryKeepingIdAndAllowsCaseOnlySpellingChange() {
        Category sql = categories.save(new Category(0, "SQL"));
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                RENAME_OPTION, "1", "Sql", BACK_OPTION);
        ManageCategoriesFlow flow = new ManageCategoriesFlow(console, categoryService);

        flow.run(admin);

        String printed = console.capturedOutput();
        Category renamed = categories.findById(sql.id()).orElseThrow();
        assertTrue(printed.contains("1. SQL"));
        assertTrue(printed.contains(ManageCategoriesFlow.CATEGORY_NUMBER_PROMPT));
        assertTrue(printed.contains("Category renamed: Sql."));
        assertEquals(sql.id(), renamed.id());
        assertEquals("Sql", renamed.name());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void renamingToDuplicateNamePrintsCategoryAlreadyExistsWithoutStackTrace() {
        categories.save(new Category(0, "Java"));
        Category sql = categories.save(new Category(0, "SQL"));
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                RENAME_OPTION, "2", "java", BACK_OPTION);
        ManageCategoriesFlow flow = new ManageCategoriesFlow(console, categoryService);

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Category already exists"));
        assertEquals("SQL", categories.findById(sql.id()).orElseThrow().name());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void renamingWhenNoCategoriesExistPrintsEmptyMessageWithoutPrompting() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(RENAME_OPTION, BACK_OPTION);
        ManageCategoriesFlow flow = new ManageCategoriesFlow(console, categoryService);

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(ManageCategoriesFlow.EMPTY_MESSAGE));
        assertFalse(printed.contains(ManageCategoriesFlow.CATEGORY_NUMBER_PROMPT));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void nonNumericAndOutOfRangeCategoryNumbersAreReprompted() {
        Category sql = categories.save(new Category(0, "SQL"));
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                RENAME_OPTION, "abc", "9", "1", "Sql", BACK_OPTION);
        ManageCategoriesFlow flow = new ManageCategoriesFlow(console, categoryService);

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Please enter a number."));
        assertTrue(printed.contains(ManageCategoriesFlow.INVALID_OPTION_MESSAGE));
        assertTrue(printed.contains("Category renamed: Sql."));
        assertEquals("Sql", categories.findById(sql.id()).orElseThrow().name());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void blankRenamePrintsValidationMessageWithoutStackTrace() {
        Category sql = categories.save(new Category(0, "SQL"));
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                RENAME_OPTION, "1", "  ", BACK_OPTION);
        ManageCategoriesFlow flow = new ManageCategoriesFlow(console, categoryService);

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Category name is required."));
        assertEquals("SQL", categories.findById(sql.id()).orElseThrow().name());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void reviewerCannotRenameViaManageCategoriesFlowWithoutStackTrace() {
        Category sql = categories.save(new Category(0, "SQL"));
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                RENAME_OPTION, String.valueOf(sql.id()), "Sql", BACK_OPTION);
        ManageCategoriesFlow flow = new ManageCategoriesFlow(console, categoryService);

        flow.run(reviewer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Admin permission is required."));
        assertEquals("SQL", categories.findById(sql.id()).orElseThrow().name());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void cancelAtTheCategoryNumberPromptPrintsCancelled() {
        categories.save(new Category(0, "SQL"));
        ScriptedConsoleIO console = new ScriptedConsoleIO(RENAME_OPTION, "/back", BACK_OPTION);
        ManageCategoriesFlow flow = new ManageCategoriesFlow(console, categoryService);

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(InputCancel.FLOW_CANCEL_HINT));
        assertTrue(printed.contains(InputCancel.CANCELLED_MESSAGE));
        assertEquals("SQL", categories.findByName("SQL").orElseThrow().name());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void developerIsRefusedWithoutSubmenuOrStackTrace() {
        ScriptedConsoleIO console = new ScriptedConsoleIO();
        ManageCategoriesFlow flow = new ManageCategoriesFlow(console, categoryService);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Reviewer or admin permission is required."));
        assertFalse(printed.contains("1. " + ManageCategoriesFlow.VIEW_LABEL));
        assertFalse(printed.contains(ManageCategoriesFlow.RENAME_LABEL));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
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
}
