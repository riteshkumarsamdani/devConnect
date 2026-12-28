package com.devconnect.repository.memory;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.exception.DuplicateException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.UserRepository;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

public final class InMemoryUserRepository implements UserRepository {

    private final InMemoryStore store;

    public InMemoryUserRepository() {
        this(new InMemoryStore());
    }

    public InMemoryUserRepository(InMemoryStore store) {
        this.store = Objects.requireNonNull(store, "store");
    }

    @Override
    public User save(User user) {
        User incoming = requireUser(user);
        rejectDuplicateUsername(incoming.username());
        rejectDuplicateEmail(incoming.email());
        if (incoming.id() > 0 && store.users.containsKey(incoming.id())) {
            throw new DuplicateException("User id " + incoming.id() + " is already in use.");
        }
        int userId = store.userIds.assign(incoming.id());
        User saved = copyWithId(incoming, userId);
        store.users.put(userId, saved);
        return saved;
    }

    @Override
    public Optional<User> findById(int userId) {
        return Optional.ofNullable(store.users.get(userId));
    }

    @Override
    public Optional<User> findDisplayById(int userId) {
        return findById(userId).map(User::toDisplayUser);
    }

    @Override
    public Optional<User> findByUsername(String username) {
        String lookup = lookupKey(username);
        return store.users.values().stream()
                .filter(user -> lookupKey(user.username()).equals(lookup))
                .findFirst();
    }

    @Override
    public boolean existsByUsername(String username) {
        return findByUsername(username).isPresent();
    }

    @Override
    public boolean existsByEmail(String email) {
        String lookup = lookupKey(email);
        return store.users.values().stream()
                .anyMatch(user -> lookupKey(user.email()).equals(lookup));
    }

    @Override
    public List<User> findAll() {
        return List.copyOf(store.users.values());
    }

    @Override
    public List<User> findAllForDisplay() {
        return store.users.values().stream().map(User::toDisplayUser).toList();
    }

    @Override
    public void updateRole(int userId, Role role) {
        User existing = requireExisting(userId);
        store.users.put(userId, existing.withRole(role));
    }

    @Override
    public void updateActive(int userId, boolean active) {
        User existing = requireExisting(userId);
        store.users.put(userId, existing.withActive(active));
    }

    @Override
    public void updatePasswordHash(int userId, String passwordHash) {
        User existing = requireExisting(userId);
        store.users.put(
                userId,
                new User(
                        existing.id(),
                        existing.fullName(),
                        existing.username(),
                        existing.email(),
                        passwordHash,
                        existing.role(),
                        existing.active()));
    }

    @Override
    public int countActiveAdmins() {
        return (int) store.users.values().stream()
                .filter(user -> user.isAdmin() && user.active())
                .count();
    }

    private void rejectDuplicateUsername(String username) {
        if (existsByUsername(username)) {
            throw new DuplicateException("Username '" + username + "' is already in use.");
        }
    }

    private void rejectDuplicateEmail(String email) {
        if (existsByEmail(email)) {
            throw new DuplicateException("Email '" + email + "' is already in use.");
        }
    }

    private User requireExisting(int userId) {
        return findById(userId).orElseThrow(() -> new NotFoundException("User " + userId + " was not found."));
    }

    private static User copyWithId(User user, int userId) {
        return new User(
                userId,
                user.fullName(),
                user.username(),
                user.email(),
                user.passwordHash(),
                user.role(),
                user.active());
    }

    private static User requireUser(User user) {
        if (user == null) {
            throw new ValidationException("User is required.");
        }
        return user;
    }

    private static String lookupKey(String value) {
        if (value == null || value.isBlank()) {
            throw new ValidationException("Lookup value is required.");
        }
        return value.trim().toLowerCase(Locale.ROOT);
    }
}
