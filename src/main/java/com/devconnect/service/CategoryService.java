package com.devconnect.service;

import com.devconnect.domain.Category;
import com.devconnect.domain.User;
import com.devconnect.exception.DuplicateException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.repository.CategoryRepository;
import java.util.List;
import java.util.Objects;

/**
 * Lists, adds, and renames technology categories. Reviewers may view and add; only administrators may rename.
 */
public final class CategoryService {

    static final String CATEGORY_ALREADY_EXISTS = "Category already exists";

    private final AccessPolicy accessPolicy;
    private final CategoryRepository categories;

    public CategoryService(AccessPolicy accessPolicy, CategoryRepository categories) {
        this.accessPolicy = Objects.requireNonNull(accessPolicy, "accessPolicy");
        this.categories = Objects.requireNonNull(categories, "categories");
    }

    public List<Category> listCategories(User actor) {
        accessPolicy.requireReviewerOrAdmin(actor);
        return categories.findAll();
    }

    public List<Category> listCategoriesForAuthoring(User actor) {
        accessPolicy.requireAuthor(actor);
        return categories.findAll();
    }

    public Category addCategory(User actor, String name) {
        accessPolicy.requireReviewerOrAdmin(actor);
        Category candidate = new Category(0, name);
        if (categories.findByName(candidate.name()).isPresent()) {
            throw new DuplicateException(CATEGORY_ALREADY_EXISTS);
        }
        return categories.save(candidate);
    }

    public Category renameCategory(User actor, int categoryId, String newName) {
        accessPolicy.requireAdmin(actor);
        Category existing = categories.findById(categoryId)
                .orElseThrow(() -> new NotFoundException("Category " + categoryId + " was not found."));
        String displayName = new Category(0, newName).name();
        categories.findByName(displayName)
                .filter(other -> other.id() != categoryId)
                .ifPresent(other -> {
                    throw new DuplicateException(CATEGORY_ALREADY_EXISTS);
                });
        categories.rename(categoryId, displayName);
        return new Category(existing.id(), displayName);
    }
}
