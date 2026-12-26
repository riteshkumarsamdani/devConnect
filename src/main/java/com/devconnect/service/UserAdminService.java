package com.devconnect.service;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.dto.UserSummary;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.UserRepository;
import java.util.List;
import java.util.Objects;

/**
 * Lists user accounts and changes roles for administration. Password hashes are omitted from the returned rows.
 */
public final class UserAdminService {

    static final String OWN_ROLE_CHANGE_REFUSED = "You cannot change your own role";
    static final String LAST_ADMIN_DEMOTION_REFUSED = "The last active administrator cannot be demoted";
    static final String ROLE_REQUIRED = "Role is required.";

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

    public UserSummary changeRole(User actor, int userId, Role newRole) {
        accessPolicy.requireAdmin(actor);
        Role requiredRole = requireRole(newRole);
        User target = users.findById(userId)
                .orElseThrow(() -> new NotFoundException("User " + userId + " was not found."));
        if (target.id() == actor.id()) {
            throw new ValidationException(OWN_ROLE_CHANGE_REFUSED);
        }
        if (requiredRole != Role.ADMIN) {
            requireNotLastActiveAdmin(target, LAST_ADMIN_DEMOTION_REFUSED);
        }
        users.updateRole(userId, requiredRole);
        return toSummary(target.withRole(requiredRole));
    }

    private void requireNotLastActiveAdmin(User target, String message) {
        if (target.isAdmin() && target.active() && users.countActiveAdmins() <= 1) {
            throw new ValidationException(message);
        }
    }

    private static Role requireRole(Role role) {
        if (role == null) {
            throw new ValidationException(ROLE_REQUIRED);
        }
        return role;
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
