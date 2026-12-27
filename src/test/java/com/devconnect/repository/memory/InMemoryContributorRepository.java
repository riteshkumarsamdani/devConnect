package com.devconnect.repository.memory;

import com.devconnect.domain.User;
import com.devconnect.repository.ContributorRepository;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

public final class InMemoryContributorRepository implements ContributorRepository {

    private final InMemoryStore store;

    public InMemoryContributorRepository() {
        this(new InMemoryStore());
    }

    public InMemoryContributorRepository(InMemoryStore store) {
        this.store = Objects.requireNonNull(store, "store");
    }

    @Override
    public void addIfAbsent(int articleId, int userId) {
        store.contributorIdsByArticle
                .computeIfAbsent(articleId, ignored -> new LinkedHashSet<>())
                .add(userId);
    }

    @Override
    public List<User> findByArticle(int articleId) {
        List<User> contributors = new ArrayList<>();
        for (int userId : store.contributorIdsByArticle.getOrDefault(articleId, new LinkedHashSet<>())) {
            User user = store.users.get(userId);
            if (user != null) {
                contributors.add(user);
            }
        }
        return List.copyOf(contributors);
    }
}
