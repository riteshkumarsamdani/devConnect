package com.devconnect.cli;

import com.devconnect.domain.Category;
import com.devconnect.domain.User;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.DuplicateException;
import com.devconnect.exception.ValidationException;
import com.devconnect.service.CategoryService;
import java.util.List;
import java.util.Objects;

/**
 * Lets a reviewer or administrator view and add technology categories. Rename and delete are not offered.
 */
public final class CategoriesFlow {

    static final String HEADING = "Categories";
    static final String VIEW_LABEL = "View categories";
    static final String ADD_LABEL = "Add category";
    static final String BACK_LABEL = "Back";
    static final String NAME_PROMPT = "Category name: ";
    static final String EMPTY_MESSAGE = "No categories found";

    private final ConsoleIO console;
    private final CategoryService categoryService;

    public CategoriesFlow(ConsoleIO console, CategoryService categoryService) {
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
        console.print(InputCancel.FLOW_CANCEL_HINT);
        new CategoriesMenu(signedInUser).show();
    }

    private void printCategories(User signedInUser) {
        List<Category> listed = categoryService.listCategories(signedInUser);
        if (listed.isEmpty()) {
            console.print(EMPTY_MESSAGE);
            console.print("");
            return;
        }
        console.print(HEADING);
        for (int index = 0; index < listed.size(); index++) {
            console.print((index + 1) + ". " + listed.get(index).name());
        }
        console.print("");
    }

    private final class CategoriesMenu extends AbstractMenu {

        private final User signedInUser;

        private CategoriesMenu(User signedInUser) {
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
                    new MenuOption(BACK_LABEL, () -> false));
        }

        private boolean viewCategories() {
            try {
                printCategories(signedInUser);
            } catch (AuthorizationException
                    | ValidationException
                    | DuplicateException
                    | DataAccessException failure) {
                console.print(failure.getMessage());
                console.print("");
            }
            return true;
        }

        private boolean addCategory() {
            try {
                String name = ConsolePrompts.readCancellableOptional(console, NAME_PROMPT);
                Category saved = categoryService.addCategory(signedInUser, name);
                console.print("Category added: " + saved.name() + ".");
                console.print("");
            } catch (InputCancel.CancelledInputException cancelled) {
                InputCancel.printCancelled(console);
            } catch (AuthorizationException
                    | ValidationException
                    | DuplicateException
                    | DataAccessException failure) {
                console.print(failure.getMessage());
                console.print("");
            }
            return true;
        }
    }
}
