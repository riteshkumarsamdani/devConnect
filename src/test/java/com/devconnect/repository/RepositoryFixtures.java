package com.devconnect.repository;

import com.devconnect.domain.Article;
import com.devconnect.domain.Category;
import com.devconnect.domain.CodeSnippet;
import com.devconnect.domain.Role;
import com.devconnect.domain.Solution;
import com.devconnect.domain.Tag;
import com.devconnect.domain.User;
import com.devconnect.domain.VerificationStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

final class RepositoryFixtures {

    static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 21, 10, 0);

    private RepositoryFixtures() {
    }

    static User unsavedUser(String username, String email) {
        return new User(0, username + " Example", username, email, "stored-hash-" + username, Role.DEVELOPER, true);
    }

    static User unsavedAlice() {
        return unsavedUser("Alice", "Alice@devconnect.local");
    }

    static Category unsavedCategory(String name) {
        return new Category(0, name);
    }

    static Article unsavedArticle(User author, Category category) {
        return unsavedArticle("Nightly batch deadlock", author, category, List.of());
    }

    static Article unsavedArticle(String title, User author, Category category) {
        return unsavedArticle(title, author, category, List.of());
    }

    static Article unsavedArticleWithSnippet(User author, Category category) {
        return unsavedArticle(
                "Nightly batch deadlock",
                author,
                category,
                List.of(new CodeSnippet(0, "SQL", "LOCK TABLE parent;", "Lock parent first.")));
    }

    private static Article unsavedArticle(String title, User author, Category category, List<CodeSnippet> snippets) {
        return new Article(
                0,
                title,
                category,
                "Two updates wait on each other.",
                "PostgreSQL 16",
                "Lock order differs between jobs.",
                "Lock the parent row first.",
                VerificationStatus.UNVERIFIED,
                author,
                1,
                CREATED_AT,
                CREATED_AT,
                List.of(new Solution(
                        0,
                        "Lock tables in a fixed order",
                        "Acquire locks from parent to child.",
                        author,
                        CREATED_AT,
                        snippets)),
                List.of(new Tag(0, "deadlock")),
                Set.of());
    }
}
