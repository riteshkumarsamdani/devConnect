package com.devconnect.service;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.dto.UserSummary;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.UserRepository;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Lists user accounts, changes roles, and activates or deactivates accounts for administration.
 * Password hashes are omitted from the returned rows.
 */
public final class UserAdminService {

    static final String OWN_ROLE_CHANGE_REFUSED = "You cannot change your own role";
    static final String LAST_ADMIN_DEMOTION_REFUSED = "The last active administrator cannot be demoted";
    static final String OWN_DEACTIVATION_REFUSED = "You cannot deactivate your own account";
    static final String LAST_ADMIN_DEACTIVATION_REFUSED =
            "The last active administrator cannot be deactivated";
    static final String ROLE_REQUIRED = "Role is required.";
    public static final String OWN_PASSWORD_RESET_REFUSED = "Use Change password to update your own password.";

    private final AccessPolicy accessPolicy;
    private final UserRepository users;
    private final PasswordHasher passwordHasher;

    public UserAdminService(AccessPolicy accessPolicy, UserRepository users, PasswordHasher passwordHasher) {
        this.accessPolicy = Objects.requireNonNull(accessPolicy, "accessPolicy");
        this.users = Objects.requireNonNull(users, "users");
        this.passwordHasher = Objects.requireNonNull(passwordHasher, "passwordHasher");
    }

    public List<UserSummary> listUsers(User actor) {
        accessPolicy.requireAdmin(actor);
        return users.findAllForDisplay().stream()
                .map(UserAdminService::toSummary)
                .toList();
    }

    public UserSummary changeRole(User actor, int userId, Role newRole) {
        accessPolicy.requireAdmin(actor);
        Role requiredRole = requireRole(newRole);
        User target = requireUser(userId);
        if (target.id() == actor.id()) {
            throw new ValidationException(OWN_ROLE_CHANGE_REFUSED);
        }
        if (requiredRole != Role.ADMIN) {
            requireNotLastActiveAdmin(target, LAST_ADMIN_DEMOTION_REFUSED);
        }
        users.updateRole(userId, requiredRole);
        return toSummary(target.withRole(requiredRole));
    }

    public UserSummary setActive(User actor, int userId, boolean active) {
        accessPolicy.requireAdmin(actor);
        User target = requireUser(userId);
        if (!active) {
            if (target.id() == actor.id()) {
                throw new ValidationException(OWN_DEACTIVATION_REFUSED);
            }
            requireNotLastActiveAdmin(target, LAST_ADMIN_DEACTIVATION_REFUSED);
        }
        users.updateActive(userId, active);
        return toSummary(target.withActive(active));
    }

    /**
     * Rejects a missing or blank password using the same rule as authentication.
     */
    public void validateNewPassword(char[] password) {
        AuthService.requirePassword(password);
    }

    public UserSummary resetPassword(User actor, int targetUserId, char[] newPassword) {
        try {
            accessPolicy.requireAdmin(actor);
            if (actor.id() == targetUserId) {
                throw new ValidationException(OWN_PASSWORD_RESET_REFUSED);
            }
            AuthService.requirePassword(newPassword);
            User target = requireUser(targetUserId);
            users.updatePasswordHash(target.id(), passwordHasher.hash(newPassword));
            return toSummary(target);
        } finally {
            if (newPassword != null) {
                Arrays.fill(newPassword, '\0');
            }
        }
    }

    private User requireUser(int userId) {
        return users.findDisplayById(userId)
                .orElseThrow(() -> new NotFoundException("User " + userId + " was not found."));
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
