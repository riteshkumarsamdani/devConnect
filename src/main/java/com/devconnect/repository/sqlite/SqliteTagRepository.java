package com.devconnect.repository.sqlite;

import com.devconnect.domain.Tag;
import com.devconnect.exception.DataAccessException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.SqlExecutor;
import com.devconnect.repository.TagRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;

public final class SqliteTagRepository implements TagRepository {

    private static final String INSERT_TAG = "INSERT INTO tags(name) VALUES (?) ON CONFLICT(name) DO NOTHING";
    private static final String FIND_BY_NAME = "SELECT id, name FROM tags WHERE name = ?";

    private final SqlExecutor sqlExecutor;

    public SqliteTagRepository(ConnectionProvider connectionProvider) {
        this(new SqlExecutor(Objects.requireNonNull(connectionProvider, "connectionProvider")));
    }

    public SqliteTagRepository(SqlExecutor sqlExecutor) {
        this.sqlExecutor = Objects.requireNonNull(sqlExecutor, "sqlExecutor");
    }

    @Override
    public Tag findOrCreate(String tagName) {
        String storedName = storedName(tagName);
        sqlExecutor.update(INSERT_TAG, "The tag could not be saved.", storedName);
        return sqlExecutor
                .queryOne(FIND_BY_NAME, "The tag could not be loaded.", this::mapTag, storedName)
                .orElseThrow(() -> new DataAccessException("The tag could not be loaded."));
    }

    private Tag mapTag(ResultSet resultSet) throws SQLException {
        return new Tag(resultSet.getInt("id"), resultSet.getString("name"));
    }

    private static String storedName(String tagName) {
        return new Tag(0, tagName).name();
    }
}
