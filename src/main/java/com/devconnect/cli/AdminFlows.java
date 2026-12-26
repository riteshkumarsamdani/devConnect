package com.devconnect.cli;

import java.util.Objects;

/**
 * Administration CLI collaborators passed into the admin menu.
 */
public record AdminFlows(UserListFlow userList, ChangeRoleFlow changeRole) {

    public AdminFlows {
        Objects.requireNonNull(userList, "userList");
        Objects.requireNonNull(changeRole, "changeRole");
    }
}
