package com.devconnect.repository.sqlite;

import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.ArticleSummary;
import com.devconnect.dto.SearchCriteria;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.ValidationException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.SqlExecutor;
import com.devconnect.repository.SearchRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

public final class SqliteSearchRepository implements SearchRepository {

    static final String EMPTY_CRITERIA_MESSAGE = "Enter a keyword or choose a filter";
    static final String FILTERS_NOT_SUPPORTED = "Search filters are not supported yet.";
    private static final String SEARCH_FAILED = "Articles could not be searched.";
    private static final int KEYWORD_CLAUSE_COUNT = 9;
    private static final String SEARCH_BY_KEYWORD = """
            SELECT DISTINCT
              a.id,
              a.title,
              c.name AS technology,
              a.verification_status
            FROM articles a
            JOIN categories c ON c.id = a.category_id
            LEFT JOIN solutions s ON s.article_id = a.id
            LEFT JOIN code_snippets cs ON cs.solution_id = s.id
            LEFT JOIN article_tags at ON at.article_id = a.id
            LEFT JOIN tags t ON t.id = at.tag_id
            WHERE LOWER(a.title) LIKE ? ESCAPE '\\'
               OR LOWER(a.problem_description) LIKE ? ESCAPE '\\'
               OR LOWER(a.environment) LIKE ? ESCAPE '\\'
               OR LOWER(a.root_cause) LIKE ? ESCAPE '\\'
               OR LOWER(a.troubleshooting_steps) LIKE ? ESCAPE '\\'
               OR LOWER(s.title) LIKE ? ESCAPE '\\'
               OR LOWER(s.explanation) LIKE ? ESCAPE '\\'
               OR LOWER(cs.explanation) LIKE ? ESCAPE '\\'
               OR LOWER(t.name) LIKE ? ESCAPE '\\'
            ORDER BY a.id
            """;

    private final SqlExecutor sqlExecutor;

    public SqliteSearchRepository(ConnectionProvider connectionProvider) {
        this.sqlExecutor = new SqlExecutor(Objects.requireNonNull(connectionProvider, "connectionProvider"));
    }

    @Override
    public List<ArticleSummary> search(SearchCriteria criteria) {
        SearchCriteria keywordOnly = requireKeywordOnly(criteria);
        String pattern = LikePattern.contains(keywordOnly.keyword());
        return sqlExecutor.query(
                SEARCH_BY_KEYWORD, SEARCH_FAILED, this::mapSummary, repeatedPattern(pattern));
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

    private static SearchCriteria requireKeywordOnly(SearchCriteria criteria) {
        if (criteria == null || !criteria.hasAnyCriterion()) {
            throw new ValidationException(EMPTY_CRITERIA_MESSAGE);
        }
        if (hasUnsupportedFilter(criteria)) {
            throw new ValidationException(FILTERS_NOT_SUPPORTED);
        }
        return criteria;
    }

    private static boolean hasUnsupportedFilter(SearchCriteria criteria) {
        return criteria.categoryId() != null || !isBlank(criteria.tag()) || criteria.status() != null;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static Object[] repeatedPattern(String pattern) {
        Object[] parameters = new Object[KEYWORD_CLAUSE_COUNT];
        Arrays.fill(parameters, pattern);
        return parameters;
    }

    private static VerificationStatus statusFrom(String storedStatus) {
        try {
            return VerificationStatus.valueOf(storedStatus);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new DataAccessException("A stored article status is invalid.", exception);
        }
    }
}
