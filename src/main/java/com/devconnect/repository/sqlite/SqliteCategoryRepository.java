package com.devconnect.repository.sqlite;

import com.devconnect.domain.Category;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.SqlExecutor;
import com.devconnect.repository.CategoryRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class SqliteCategoryRepository implements CategoryRepository {

    private static final String INSERT_CATEGORY = "INSERT INTO categories (name) VALUES (?)";
    private static final String INSERT_CATEGORY_WITH_ID = "INSERT INTO categories (id, name) VALUES (?, ?)";
    private static final String FIND_BY_ID = "SELECT id, name FROM categories WHERE id = ?";
    private static final String FIND_BY_NAME = "SELECT id, name FROM categories WHERE name = ?";
    private static final String FIND_ALL = "SELECT id, name FROM categories ORDER BY name";
    private static final String RENAME_CATEGORY = "UPDATE categories SET name = ? WHERE id = ?";

    private final SqlExecutor sqlExecutor;

    public SqliteCategoryRepository(ConnectionProvider connectionProvider) {
        this(new SqlExecutor(Objects.requireNonNull(connectionProvider, "connectionProvider")));
    }

    public SqliteCategoryRepository(SqlExecutor sqlExecutor) {
        this.sqlExecutor = Objects.requireNonNull(sqlExecutor, "sqlExecutor");
    }

    @Override
    public Category save(Category category) {
        Category incoming = requireCategory(category);
        if (incoming.id() > 0) {
            sqlExecutor.update(
                    INSERT_CATEGORY_WITH_ID, "The category could not be saved.", incoming.id(), incoming.name());
            return incoming;
        }
        int generatedId = sqlExecutor.insertReturningId(
                INSERT_CATEGORY, "The category could not be saved.", incoming.name());
        return new Category(generatedId, incoming.name());
    }

    @Override
    public Optional<Category> findById(int categoryId) {
        return sqlExecutor.queryOne(FIND_BY_ID, "The category could not be loaded.", this::mapCategory, categoryId);
    }

    @Override
    public Optional<Category> findByName(String name) {
        return sqlExecutor.queryOne(
                FIND_BY_NAME, "The category could not be loaded.", this::mapCategory, storedName(name));
    }

    @Override
    public List<Category> findAll() {
        return sqlExecutor.query(FIND_ALL, "Categories could not be loaded.", this::mapCategory);
    }

    @Override
    public void rename(int categoryId, String newName) {
        String displayName = storedName(newName);
        int updatedRows = sqlExecutor.update(
                RENAME_CATEGORY, "The category could not be renamed.", displayName, categoryId);
        if (updatedRows == 0) {
            throw new NotFoundException("Category " + categoryId + " was not found.");
        }
        if (updatedRows != 1) {
            throw new DataAccessException("The category could not be renamed.");
        }
    }

    private Category mapCategory(ResultSet resultSet) throws SQLException {
        return new Category(resultSet.getInt("id"), resultSet.getString("name"));
    }

    private static Category requireCategory(Category category) {
        if (category == null) {
            throw new ValidationException("Category is required.");
        }
        return category;
    }

    private static String storedName(String name) {
        return new Category(0, name).name();
    }
}
