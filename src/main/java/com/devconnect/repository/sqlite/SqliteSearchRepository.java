package com.devconnect.repository.sqlite;

import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.ArticleSummary;
import com.devconnect.dto.SearchCriteria;
import com.devconnect.exception.DataAccessException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.SqlExecutor;
import com.devconnect.repository.SearchRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;

public final class SqliteSearchRepository implements SearchRepository {

    private static final String SEARCH_FAILED = "Articles could not be searched.";

    private final SqlExecutor sqlExecutor;

    public SqliteSearchRepository(ConnectionProvider connectionProvider) {
        this.sqlExecutor = new SqlExecutor(Objects.requireNonNull(connectionProvider, "connectionProvider"));
    }

    @Override
    public List<ArticleSummary> search(SearchCriteria criteria) {
        SearchQueryBuilder.BuiltQuery query = SearchQueryBuilder.build(criteria);
        return sqlExecutor.query(
                query.sql(),
                SEARCH_FAILED,
                this::mapSummary,
                query.parameters().toArray());
    }

    private ArticleSummary mapSummary(ResultSet resultSet) throws SQLException {
        return new ArticleSummary(
                resultSet.getInt("id"),
                resultSet.getString("title"),
                resultSet.getString("technology"),
                statusFrom(resultSet.getString("verification_status")),
                null,
                0,
                0);
    }

    private static VerificationStatus statusFrom(String storedStatus) {
        try {
            return VerificationStatus.valueOf(storedStatus);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new DataAccessException("A stored article status is invalid.", exception);
        }
    }
}
