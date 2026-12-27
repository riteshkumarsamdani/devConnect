package com.devconnect.repository;

import com.devconnect.domain.Category;
import java.util.List;
import java.util.Optional;

public interface CategoryRepository {

    Category save(Category category);

    Optional<Category> findById(int categoryId);

    Optional<Category> findByName(String name);

    List<Category> findAll();

    void rename(int categoryId, String newName);
}
