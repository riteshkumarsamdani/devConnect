package com.devconnect.repository.memory;

import com.devconnect.domain.Category;
import com.devconnect.exception.DuplicateException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.CategoryRepository;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class InMemoryCategoryRepository implements CategoryRepository {

    private final InMemoryStore store;

    public InMemoryCategoryRepository() {
        this(new InMemoryStore());
    }

    public InMemoryCategoryRepository(InMemoryStore store) {
        this.store = Objects.requireNonNull(store, "store");
    }

    @Override
    public Category save(Category category) {
        Category incoming = requireCategory(category);
        findByName(incoming.name()).ifPresent(existing -> {
            throw new DuplicateException("Category '" + incoming.name() + "' is already in use.");
        });
        if (incoming.id() > 0 && store.categories.containsKey(incoming.id())) {
            throw new DuplicateException("Category id " + incoming.id() + " is already in use.");
        }
        int categoryId = store.categoryIds.assign(incoming.id());
        Category saved = new Category(categoryId, incoming.name());
        store.categories.put(categoryId, saved);
        return saved;
    }

    @Override
    public Optional<Category> findById(int categoryId) {
        return Optional.ofNullable(store.categories.get(categoryId));
    }

    @Override
    public Optional<Category> findByName(String name) {
        String lookup = Category.normalizeName(name);
        return store.categories.values().stream()
                .filter(category -> Category.normalizeName(category.name()).equals(lookup))
                .findFirst();
    }

    @Override
    public List<Category> findAll() {
        return store.categories.values().stream()
                .sorted(Comparator.comparing(category -> Category.normalizeName(category.name())))
                .toList();
    }

    @Override
    public void rename(int categoryId, String newName) {
        String displayName = new Category(0, newName).name();
        Category existing = store.categories.get(categoryId);
        if (existing == null) {
            throw new NotFoundException("Category " + categoryId + " was not found.");
        }
        findByName(displayName).ifPresent(other -> {
            if (other.id() != categoryId) {
                throw new DuplicateException("Category '" + displayName + "' is already in use.");
            }
        });
        store.categories.put(categoryId, new Category(categoryId, displayName));
    }

    private static Category requireCategory(Category category) {
        if (category == null) {
            throw new ValidationException("Category is required.");
        }
        return category;
    }
}
