package com.devconnect.repository;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import java.util.List;
import java.util.Optional;

public interface UserRepository {

    User save(User user);

    Optional<User> findById(int userId);

    Optional<User> findDisplayById(int userId);

    Optional<User> findByUsername(String username);

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    List<User> findAll();

    List<User> findAllForDisplay();

    void updateRole(int userId, Role role);

    void updateActive(int userId, boolean active);

    void updatePasswordHash(int userId, String passwordHash);

    int countActiveAdmins();
}
