package com.devconnect.repository.sqlite;

import com.devconnect.dto.KnowledgeBaseSummary;
import com.devconnect.dto.KnowledgeBaseSummary.CategoryCount;
import com.devconnect.dto.KnowledgeBaseSummary.TopEncounteredArticle;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.ValidationException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.SqlExecutor;
import com.devconnect.repository.ReportRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;

/**
 * SQLite knowledge-base summary queries. Reads are not wrapped in a transaction.
 */
public final class SqliteReportRepository implements ReportRepository {

    private static final String ARTICLE_TOTALS = """
            SELECT
              COUNT(*) AS total_articles,
              COALESCE(SUM(CASE WHEN verification_status = 'VERIFIED' THEN 1 ELSE 0 END), 0) AS verified_count,
              COALESCE(SUM(CASE WHEN verification_status = 'UNVERIFIED' THEN 1 ELSE 0 END), 0) AS unverified_count
            FROM articles
            """;
    private static final String COUNTS_BY_CATEGORY = """
            SELECT c.name AS technology, COUNT(a.id) AS article_count
            FROM categories c
            LEFT JOIN articles a ON a.category_id = c.id
            GROUP BY c.id, c.name
            ORDER BY c.name
            """;
    private static final String TOP_ENCOUNTERED = """
            SELECT
              a.id,
              a.title,
              c.name AS technology,
              COUNT(e.id) AS encounter_count
            FROM articles a
            JOIN categories c ON c.id = a.category_id
            JOIN encounters e ON e.article_id = a.id
            GROUP BY a.id, a.title, c.name
            HAVING COUNT(e.id) >= 1
            ORDER BY encounter_count DESC, a.title COLLATE NOCASE ASC, a.id ASC
            LIMIT ?
            """;
    private static final String TOTALS_LOAD_FAILED = "Article totals could not be loaded.";
    private static final String CATEGORY_COUNTS_LOAD_FAILED = "Category counts could not be loaded.";
    private static final String TOP_ENCOUNTERED_LOAD_FAILED = "Top encountered articles could not be loaded.";

    private final SqlExecutor sqlExecutor;

    public SqliteReportRepository(ConnectionProvider connectionProvider) {
        this(new SqlExecutor(Objects.requireNonNull(connectionProvider, "connectionProvider")));
    }

    public SqliteReportRepository(SqlExecutor sqlExecutor) {
        this.sqlExecutor = Objects.requireNonNull(sqlExecutor, "sqlExecutor");
    }

    @Override
    public KnowledgeBaseSummary summarize(int topLimit) {
        if (topLimit < 1) {
            throw new ValidationException("Top limit must be positive.");
        }
        ArticleTotals totals = loadTotals();
        return new KnowledgeBaseSummary(
                totals.totalArticles(),
                totals.verifiedCount(),
                totals.unverifiedCount(),
                loadCountsByCategory(),
                loadTopEncountered(topLimit));
    }

    private ArticleTotals loadTotals() {
        return sqlExecutor
                .queryOne(ARTICLE_TOTALS, TOTALS_LOAD_FAILED, this::mapTotals)
                .orElseThrow(() -> new DataAccessException(TOTALS_LOAD_FAILED));
    }

    private List<CategoryCount> loadCountsByCategory() {
        return sqlExecutor.query(COUNTS_BY_CATEGORY, CATEGORY_COUNTS_LOAD_FAILED, this::mapCategoryCount);
    }

    private List<TopEncounteredArticle> loadTopEncountered(int topLimit) {
        return sqlExecutor.query(
                TOP_ENCOUNTERED, TOP_ENCOUNTERED_LOAD_FAILED, this::mapTopEncountered, topLimit);
    }

    private ArticleTotals mapTotals(ResultSet resultSet) throws SQLException {
        return new ArticleTotals(
                resultSet.getInt("total_articles"),
                resultSet.getInt("verified_count"),
                resultSet.getInt("unverified_count"));
    }

    private CategoryCount mapCategoryCount(ResultSet resultSet) throws SQLException {
        return new CategoryCount(resultSet.getString("technology"), resultSet.getInt("article_count"));
    }

    private TopEncounteredArticle mapTopEncountered(ResultSet resultSet) throws SQLException {
        return new TopEncounteredArticle(
                resultSet.getInt("id"),
                resultSet.getString("title"),
                resultSet.getString("technology"),
                resultSet.getInt("encounter_count"));
    }

    private record ArticleTotals(int totalArticles, int verifiedCount, int unverifiedCount) {
    }
}
