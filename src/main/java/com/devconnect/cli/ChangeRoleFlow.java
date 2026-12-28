package com.devconnect.cli;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.dto.UserSummary;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.service.UserAdminService;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;

/**
 * Lets an administrator change another user's role and returns to the caller menu.
 */
public final class ChangeRoleFlow {

    static final String HEADING = "Change user role";
    static final String USER_ID_PROMPT = "User ID (blank to go back): ";
    static final String ROLE_PROMPT = "New role: ";
    static final String INVALID_OPTION = "Invalid option";
    private static final String DEVELOPER_OPTION = "1. DEVELOPER";
    private static final String REVIEWER_OPTION = "2. REVIEWER";
    private static final String ADMIN_OPTION = "3. ADMIN";
    private static final int DEVELOPER_SELECTION = 1;
    private static final int REVIEWER_SELECTION = 2;
    private static final int ADMIN_SELECTION = 3;

    private final ConsoleIO console;
    private final UserAdminService userAdminService;

    public ChangeRoleFlow(ConsoleIO console, UserAdminService userAdminService) {
        this.console = Objects.requireNonNull(console, "console");
        this.userAdminService = Objects.requireNonNull(userAdminService, "userAdminService");
    }

    public void run(User signedInUser) {
        console.print(HEADING);
        try {
            List<UserSummary> users = userAdminService.listUsers(signedInUser);
            if (users.isEmpty()) {
                console.print(UserListFlow.EMPTY_MESSAGE);
                console.print("");
                return;
            }
            UserListFlow.printAlignedUsers(console, users);
            OptionalInt userId = readUserId();
            if (userId.isEmpty()) {
                return;
            }
            UserSummary target = findTargetUser(users, userId.getAsInt());
            console.print("User: " + target.fullName() + " (" + target.username() + ")");
            console.print("Current role: " + target.role());
            Role newRole = readRole();
            UserSummary updated = userAdminService.changeRole(signedInUser, userId.getAsInt(), newRole);
            console.print("Role updated: " + updated.username() + " is now " + updated.role() + ".");
            console.print("");
        } catch (InputCancel.CancelledInputException cancelled) {
            InputCancel.printCancelled(console);
        } catch (AuthorizationException
                | ValidationException
                | NotFoundException
                | DataAccessException failure) {
            console.print(failure.getMessage());
            console.print("");
        }
    }

    private OptionalInt readUserId() {
        while (true) {
            String rawChoice = console.readLine(USER_ID_PROMPT);
            if (rawChoice == null || rawChoice.isBlank()) {
                return OptionalInt.empty();
            }
            if (InputCancel.isCancel(rawChoice)) {
                InputCancel.printCancelled(console);
                return OptionalInt.empty();
            }
            try {
                return OptionalInt.of(Integer.parseInt(rawChoice.trim()));
            } catch (NumberFormatException invalidNumber) {
                console.print(ConsoleIO.ENTER_A_NUMBER_MESSAGE);
            }
        }
    }

    private UserSummary findTargetUser(List<UserSummary> users, int userId) {
        return users.stream()
                .filter(user -> user.id() == userId)
                .findFirst()
                .orElseThrow(() -> new NotFoundException("User " + userId + " was not found."));
    }

    private Role readRole() {
        console.print(DEVELOPER_OPTION);
        console.print(REVIEWER_OPTION);
        console.print(ADMIN_OPTION);
        while (true) {
            String rawChoice = console.readLine(ROLE_PROMPT);
            if (InputCancel.isCancel(rawChoice)) {
                throw InputCancel.cancelled();
            }
            Integer selection = parseInteger(rawChoice);
            if (selection == null) {
                console.print(ConsoleIO.ENTER_A_NUMBER_MESSAGE);
                continue;
            }
            if (selection == DEVELOPER_SELECTION) {
                return Role.DEVELOPER;
            }
            if (selection == REVIEWER_SELECTION) {
                return Role.REVIEWER;
            }
            if (selection == ADMIN_SELECTION) {
                return Role.ADMIN;
            }
            console.print(INVALID_OPTION);
        }
    }

    private static Integer parseInteger(String rawChoice) {
        try {
            return Integer.valueOf(rawChoice.trim());
        } catch (NumberFormatException invalidNumber) {
            return null;
        }
    }
}
