package com.devconnect.service;

import com.devconnect.domain.User;
import com.devconnect.dto.UserSummary;
import com.devconnect.repository.UserRepository;
import java.util.List;
import java.util.Objects;

/**
 * Lists user accounts for administration. Password hashes are omitted from the returned rows.
 */
public final class UserAdminService {

    private final AccessPolicy accessPolicy;
    private final UserRepository users;

    public UserAdminService(AccessPolicy accessPolicy, UserRepository users) {
        this.accessPolicy = Objects.requireNonNull(accessPolicy, "accessPolicy");
        this.users = Objects.requireNonNull(users, "users");
    }

    public List<UserSummary> listUsers(User actor) {
        accessPolicy.requireAdmin(actor);
        return users.findAll().stream()
                .map(UserAdminService::toSummary)
                .toList();
    }

    private static UserSummary toSummary(User user) {
        return new UserSummary(
                user.id(),
                user.fullName(),
                user.username(),
                user.email(),
                user.role(),
                user.active());
    }
}
