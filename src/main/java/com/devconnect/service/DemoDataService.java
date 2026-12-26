package com.devconnect.service;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.exception.DuplicateException;
import com.devconnect.repository.TransactionManager;
import com.devconnect.repository.UserRepository;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Loads the four demo accounts used to demonstrate role-based menus on an empty user table.
 * A second load is refused when any demo username is already present.
 */
public final class DemoDataService {

    static final String ALREADY_LOADED_MESSAGE = "Demo data is already loaded";

    private static final List<DemoUserSpec> DEMO_USERS = List.of(
            new DemoUserSpec("Ada Admin", "admin", "admin@devconnect.local", "admin-demo-123", Role.ADMIN),
            new DemoUserSpec("Rita Reviewer", "rita", "rita@devconnect.local", "rita-demo-123", Role.REVIEWER),
            new DemoUserSpec("Alice Dev", "alice", "alice@devconnect.local", "alice-demo-123", Role.DEVELOPER),
            new DemoUserSpec("Bob Dev", "bob", "bob@devconnect.local", "bob-demo-123", Role.DEVELOPER));

    private final UserRepository users;
    private final PasswordHasher passwordHasher;
    private final TransactionManager transactionManager;

    public DemoDataService(
            UserRepository users, PasswordHasher passwordHasher, TransactionManager transactionManager) {
        this.users = Objects.requireNonNull(users, "users");
        this.passwordHasher = Objects.requireNonNull(passwordHasher, "passwordHasher");
        this.transactionManager = Objects.requireNonNull(transactionManager, "transactionManager");
    }

    /**
     * Creates the four demo users in one transaction and returns their usernames.
     * Passwords are hashed before storage and are not included in the result.
     */
    public List<String> load() {
        return transactionManager.inTransaction(() -> seedDemoUsers());
    }

    private List<String> seedDemoUsers() {
        rejectIfAlreadyLoaded();
        List<String> createdUsernames = new ArrayList<>();
        for (DemoUserSpec spec : DEMO_USERS) {
            String passwordHash = hashPassword(spec.demoPassword());
            User saved = users.save(new User(
                    0,
                    spec.fullName(),
                    spec.username(),
                    spec.email(),
                    passwordHash,
                    spec.role(),
                    true));
            createdUsernames.add(saved.username());
        }
        return List.copyOf(createdUsernames);
    }

    private void rejectIfAlreadyLoaded() {
        for (DemoUserSpec spec : DEMO_USERS) {
            if (users.existsByUsername(spec.username())) {
                throw new DuplicateException(ALREADY_LOADED_MESSAGE);
            }
        }
    }

    private String hashPassword(String demoPassword) {
        char[] chars = demoPassword.toCharArray();
        try {
            return passwordHasher.hash(chars);
        } finally {
            Arrays.fill(chars, '\0');
        }
    }

    private record DemoUserSpec(
            String fullName, String username, String email, String demoPassword, Role role) {
    }
}
