package com.devconnect.domain;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

final class DomainFixtures {

    static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 21, 10, 0);

    private DomainFixtures() {
    }

    static User developer() {
        return user(1, "alice", Role.DEVELOPER);
    }

    static User reviewer() {
        return user(2, "rita", Role.REVIEWER);
    }

    static User otherReviewer() {
        return user(3, "sam", Role.REVIEWER);
    }

    static User admin() {
        return user(4, "ada", Role.ADMIN);
    }

    static User user(int id, String username, Role role) {
        return new User(
                id,
                username + " Example",
                username,
                username + "@devconnect.local",
                "stored-hash-" + username,
                role,
                true);
    }

    static Category sqlCategory() {
        return new Category(1, "SQL");
    }

    static Solution solutionBy(User author) {
        return new Solution(
                1,
                "Lock tables in a fixed order",
                "Acquire locks from parent to child.",
                author,
                CREATED_AT,
                List.of());
    }

    static Article articleBy(User author) {
        return article(author, VerificationStatus.UNVERIFIED, 1);
    }

    static Article verifiedArticleBy(User author) {
        return article(author, VerificationStatus.VERIFIED, 1);
    }

    static Article article(User author, VerificationStatus status, int currentVersion) {
        return new Article(
                10,
                "Nightly batch deadlock",
                sqlCategory(),
                "Two updates wait on each other.",
                "PostgreSQL 16",
                "Lock order differs between jobs.",
                "Lock the parent row first.",
                status,
                author,
                currentVersion,
                CREATED_AT,
                CREATED_AT,
                List.of(solutionBy(author)),
                List.of(new Tag(1, "deadlock")),
                Set.of());
    }
}
