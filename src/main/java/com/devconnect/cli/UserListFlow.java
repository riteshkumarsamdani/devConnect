package com.devconnect.cli;

import com.devconnect.domain.User;
import com.devconnect.dto.UserSummary;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.ValidationException;
import com.devconnect.service.UserAdminService;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Prints every user account for an administrator and returns to the caller menu.
 */
public final class UserListFlow {

    static final String HEADING = "All users";
    static final String EMPTY_MESSAGE = "No users found";
    static final String TABLE_HEADER = "ID | Full name | Username | Email | Role | Status";
    private static final List<String> TABLE_COLUMNS = List.of(
            "ID", "Full name", "Username", "Email", "Role", "Status");
    private static final String ACTIVE_LABEL = "Active";
    private static final String DEACTIVATED_LABEL = "Deactivated";

    private final ConsoleIO console;
    private final UserAdminService userAdminService;

    public UserListFlow(ConsoleIO console, UserAdminService userAdminService) {
        this.console = Objects.requireNonNull(console, "console");
        this.userAdminService = Objects.requireNonNull(userAdminService, "userAdminService");
    }

    public void run(User signedInUser) {
        try {
            List<UserSummary> users = userAdminService.listUsers(signedInUser);
            printUsers(users);
        } catch (AuthorizationException | ValidationException | DataAccessException failure) {
            console.print(failure.getMessage());
            console.print("");
        }
    }

    private void printUsers(List<UserSummary> users) {
        if (users.isEmpty()) {
            console.print(EMPTY_MESSAGE);
            console.print("");
            return;
        }
        console.print(HEADING);
        printAlignedUsers(console, users);
    }

    static void printAlignedUsers(ConsoleIO console, List<UserSummary> users) {
        List<List<String>> rows = new ArrayList<>();
        for (UserSummary user : users) {
            rows.add(tableRow(user));
        }
        for (String line : TableFormatter.format(TABLE_COLUMNS, rows)) {
            console.print(line);
        }
        console.print("");
    }

    private static List<String> tableRow(UserSummary user) {
        return List.of(
                String.valueOf(user.id()),
                user.fullName(),
                user.username(),
                user.email(),
                String.valueOf(user.role()),
                statusLabel(user.active()));
    }

    private static String statusLabel(boolean active) {
        return active ? ACTIVE_LABEL : DEACTIVATED_LABEL;
    }
}
