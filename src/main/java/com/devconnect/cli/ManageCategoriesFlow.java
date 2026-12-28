package com.devconnect.cli;

import com.devconnect.domain.Category;
import com.devconnect.domain.User;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.DuplicateException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.service.CategoryService;
import java.util.List;
import java.util.Objects;

/**
 * Lets an administrator view, add, and rename technology categories. Delete is not offered.
 */
public final class ManageCategoriesFlow {

    static final String HEADING = "Manage categories";
    static final String VIEW_LABEL = "View categories";
    static final String ADD_LABEL = "Add category";
    static final String RENAME_LABEL = "Rename category";
    static final String BACK_LABEL = "Back";
    static final String CATEGORY_NUMBER_PROMPT = "Category number: ";
    static final String NAME_PROMPT = "Category name: ";
    static final String NEW_NAME_PROMPT = "New category name: ";
    static final String EMPTY_MESSAGE = "No categories found";
    static final String INVALID_OPTION_MESSAGE = "Invalid option";

    private final ConsoleIO console;
    private final CategoryService categoryService;

    public ManageCategoriesFlow(ConsoleIO console, CategoryService categoryService) {
        this.console = Objects.requireNonNull(console, "console");
        this.categoryService = Objects.requireNonNull(categoryService, "categoryService");
    }

    public void run(User signedInUser) {
        try {
            categoryService.listCategories(signedInUser);
        } catch (AuthorizationException | ValidationException | DataAccessException failure) {
            console.print(failure.getMessage());
            console.print("");
            return;
        }
        new ManageCategoriesMenu(signedInUser).show();
    }

    private void printCategories(User signedInUser) {
        List<Category> listed = categoryService.listCategories(signedInUser);
        if (listed.isEmpty()) {
            console.print(EMPTY_MESSAGE);
            console.print("");
            return;
        }
        console.print(HEADING);
        printNumberedCategories(listed);
        console.print("");
    }

    private void printNumberedCategories(List<Category> listed) {
        for (int index = 0; index < listed.size(); index++) {
            console.print((index + 1) + ". " + listed.get(index).name());
        }
    }

    private final class ManageCategoriesMenu extends AbstractMenu {

        private final User signedInUser;

        private ManageCategoriesMenu(User signedInUser) {
            super(console);
            this.signedInUser = Objects.requireNonNull(signedInUser, "signedInUser");
        }

        @Override
        protected String title() {
            return HEADING;
        }

        @Override
        protected List<MenuOption> options() {
            return List.of(
                    new MenuOption(VIEW_LABEL, this::viewCategories),
                    new MenuOption(ADD_LABEL, this::addCategory),
                    new MenuOption(RENAME_LABEL, this::renameCategory),
                    new MenuOption(BACK_LABEL, () -> false));
        }

        private boolean viewCategories() {
            try {
                printCategories(signedInUser);
            } catch (AuthorizationException
                    | ValidationException
                    | DuplicateException
                    | NotFoundException
                    | DataAccessException failure) {
                console.print(failure.getMessage());
                console.print("");
            }
            return true;
        }

        private boolean addCategory() {
            try {
                String name = console.readOptional(NAME_PROMPT);
                Category saved = categoryService.addCategory(signedInUser, name);
                console.print("Category added: " + saved.name() + ".");
                console.print("");
            } catch (AuthorizationException
                    | ValidationException
                    | DuplicateException
                    | NotFoundException
                    | DataAccessException failure) {
                console.print(failure.getMessage());
                console.print("");
            }
            return true;
        }

        private boolean renameCategory() {
            try {
                List<Category> listed = categoryService.listCategories(signedInUser);
                if (listed.isEmpty()) {
                    console.print(EMPTY_MESSAGE);
                    console.print("");
                    return true;
                }
                printNumberedCategories(listed);
                Category selected = readCategorySelection(listed);
                String newName = console.readOptional(NEW_NAME_PROMPT);
                Category renamed = categoryService.renameCategory(signedInUser, selected.id(), newName);
                console.print("Category renamed: " + renamed.name() + ".");
                console.print("");
            } catch (AuthorizationException
                    | ValidationException
                    | DuplicateException
                    | NotFoundException
                    | DataAccessException failure) {
                console.print(failure.getMessage());
                console.print("");
            }
            return true;
        }

        private Category readCategorySelection(List<Category> listed) {
            while (true) {
                int selection = console.readInt(CATEGORY_NUMBER_PROMPT);
                if (selection >= 1 && selection <= listed.size()) {
                    return listed.get(selection - 1);
                }
                console.print(INVALID_OPTION_MESSAGE);
            }
        }
    }
}
