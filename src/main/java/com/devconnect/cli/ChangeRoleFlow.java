package com.devconnect.cli;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.dto.UserSummary;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.service.UserAdminService;
import java.util.Objects;

/**
 * Lets an administrator change another user's role and returns to the caller menu.
 */
public final class ChangeRoleFlow {

    static final String HEADING = "Change user role";
    static final String USER_ID_PROMPT = "User ID: ";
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
            int userId = console.readInt(USER_ID_PROMPT);
            UserSummary target = findTargetUser(signedInUser, userId);
            console.print("User: " + target.fullName() + " (" + target.username() + ")");
            console.print("Current role: " + target.role());
            Role newRole = readRole();
            UserSummary updated = userAdminService.changeRole(signedInUser, userId, newRole);
            console.print("Role updated: " + updated.username() + " is now " + updated.role() + ".");
            console.print("");
        } catch (AuthorizationException
                | ValidationException
                | NotFoundException
                | DataAccessException failure) {
            console.print(failure.getMessage());
            console.print("");
        }
    }

    private UserSummary findTargetUser(User signedInUser, int userId) {
        return userAdminService.listUsers(signedInUser).stream()
                .filter(user -> user.id() == userId)
                .findFirst()
                .orElseThrow(() -> new NotFoundException("User " + userId + " was not found."));
    }

    private Role readRole() {
        console.print(DEVELOPER_OPTION);
        console.print(REVIEWER_OPTION);
        console.print(ADMIN_OPTION);
        while (true) {
            int selection = console.readInt(ROLE_PROMPT);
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
}
