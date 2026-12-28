package com.devconnect.cli;

import java.util.Objects;

/**
 * Administration CLI collaborators passed into the admin menu.
 */
public record AdminFlows(
        UserListFlow userList,
        ChangeRoleFlow changeRole,
        ActivationFlow activation,
        ManageCategoriesFlow categories,
        AllArticlesFlow allArticles,
        SummaryFlow summary,
        ResetPasswordFlow resetPassword,
        ChangePasswordFlow changePassword) {

    public AdminFlows {
        Objects.requireNonNull(userList, "userList");
        Objects.requireNonNull(changeRole, "changeRole");
        Objects.requireNonNull(activation, "activation");
        Objects.requireNonNull(categories, "categories");
        Objects.requireNonNull(allArticles, "allArticles");
        Objects.requireNonNull(summary, "summary");
        Objects.requireNonNull(resetPassword, "resetPassword");
        Objects.requireNonNull(changePassword, "changePassword");
    }
}
