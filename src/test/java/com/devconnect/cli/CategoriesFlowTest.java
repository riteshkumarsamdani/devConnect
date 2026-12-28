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

class CategoriesFlowTest {

    private static final String VIEW_OPTION = "1";
    private static final String ADD_OPTION = "2";
    private static final String BACK_OPTION = "3";

    private InMemoryCategoryRepository categories;
    private CategoryService categoryService;
    private User reviewer;
    private User developer;

    @BeforeEach
    void setUp() {
        categories = new InMemoryCategoryRepository();
        categoryService = new CategoryService(new AccessPolicy(), categories);
        reviewer = actor(2, "rita", Role.REVIEWER);
        developer = actor(3, "alice", Role.DEVELOPER);
    }

    @Test
    void displaysViewAddAndBackOptionsWithNoRenameOrDelete() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(BACK_OPTION);
        CategoriesFlow flow = new CategoriesFlow(console, categoryService);

        flow.run(reviewer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("1. " + CategoriesFlow.VIEW_LABEL));
        assertTrue(printed.contains("2. " + CategoriesFlow.ADD_LABEL));
        assertTrue(printed.contains("3. " + CategoriesFlow.BACK_LABEL));
        assertFalse(printed.contains("Rename"));
        assertFalse(printed.contains("Delete"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void listsCategoriesAlphabetically() {
        categories.save(new Category(0, "SQL"));
        categories.save(new Category(0, "aws"));
        categories.save(new Category(0, "Java"));
        ScriptedConsoleIO console = new ScriptedConsoleIO(VIEW_OPTION, BACK_OPTION);
        CategoriesFlow flow = new CategoriesFlow(console, categoryService);

        flow.run(reviewer);

        String printed = console.capturedOutput();
        int aws = printed.indexOf("aws");
        int java = printed.indexOf("Java");
        int sql = printed.indexOf("SQL");
        assertTrue(printed.contains(CategoriesFlow.HEADING));
        assertTrue(printed.contains("1. aws"));
        assertTrue(printed.contains("2. Java"));
        assertTrue(printed.contains("3. SQL"));
        assertTrue(aws >= 0 && java > aws && sql > java);
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void addsTrimmedCategoryAndReturnsToMenu() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(ADD_OPTION, " Rust ", BACK_OPTION);
        CategoriesFlow flow = new CategoriesFlow(console, categoryService);

        flow.run(reviewer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Category added: Rust."));
        assertEquals("Rust", categories.findByName("Rust").orElseThrow().name());
        assertEquals(2, countOccurrences(printed, CategoriesFlow.HEADING));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void duplicateCategoryPrintsCategoryAlreadyExistsWithoutStackTrace() {
        categories.save(new Category(0, "SQL"));
        ScriptedConsoleIO console = new ScriptedConsoleIO(ADD_OPTION, "sql", BACK_OPTION);
        CategoriesFlow flow = new CategoriesFlow(console, categoryService);

        flow.run(reviewer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Category already exists"));
        assertEquals("SQL", categories.findByName("SQL").orElseThrow().name());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void blankCategoryNamePrintsValidationMessageWithoutStackTrace() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(ADD_OPTION, "  ", BACK_OPTION);
        CategoriesFlow flow = new CategoriesFlow(console, categoryService);

        flow.run(reviewer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Category name is required."));
        assertTrue(categories.findAll().isEmpty());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void cancelAtTheCategoryNamePromptPrintsCancelled() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(ADD_OPTION, "/cancel", BACK_OPTION);
        CategoriesFlow flow = new CategoriesFlow(console, categoryService);

        flow.run(reviewer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(InputCancel.FLOW_CANCEL_HINT));
        assertTrue(printed.contains(InputCancel.CANCELLED_MESSAGE));
        assertTrue(categories.findAll().isEmpty());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void developerIsRefusedWithoutSubmenuOrStackTrace() {
        ScriptedConsoleIO console = new ScriptedConsoleIO();
        CategoriesFlow flow = new CategoriesFlow(console, categoryService);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Reviewer or admin permission is required."));
        assertFalse(printed.contains("1. " + CategoriesFlow.VIEW_LABEL));
        assertFalse(printed.contains(CategoriesFlow.ADD_LABEL));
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

    private static int countOccurrences(String text, String fragment) {
        int count = 0;
        int index = 0;
        while ((index = text.indexOf(fragment, index)) >= 0) {
            count++;
            index += fragment.length();
        }
        return count;
    }
}
