package com.devconnect.repository.sqlite;

import com.devconnect.domain.Article;
import com.devconnect.domain.Category;
import com.devconnect.domain.CodeSnippet;
import com.devconnect.domain.Role;
import com.devconnect.domain.Solution;
import com.devconnect.domain.Tag;
import com.devconnect.domain.User;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.AdminArticleItem;
import com.devconnect.dto.ArticleSummary;
import com.devconnect.dto.ReviewQueueItem;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.SqlExecutor;
import com.devconnect.repository.ArticleRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public final class SqliteArticleRepository implements ArticleRepository {

    private static final String INSERT_ARTICLE = """
            INSERT INTO articles (
              title, category_id, problem_description, environment, root_cause, troubleshooting_steps,
              verification_status, author_id, current_version, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;
    private static final String INSERT_ARTICLE_WITH_ID = """
            INSERT INTO articles (
              id, title, category_id, problem_description, environment, root_cause, troubleshooting_steps,
              verification_status, author_id, current_version, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;
    private static final String INSERT_SOLUTION = """
            INSERT INTO solutions (article_id, title, explanation, created_by, created_at)
            VALUES (?, ?, ?, ?, ?)
            """;
    private static final String INSERT_SNIPPET = """
            INSERT INTO code_snippets (solution_id, language, code_text, explanation)
            VALUES (?, ?, ?, ?)
            """;
    private static final String INSERT_ARTICLE_TAG = """
            INSERT INTO article_tags (article_id, tag_id) VALUES (?, ?)
            """;
    private static final String INSERT_CONTRIBUTOR = """
            INSERT INTO article_contributors (article_id, user_id, first_contributed_at)
            VALUES (?, ?, ?)
            """;
    private static final String INSERT_TAG = "INSERT INTO tags(name) VALUES (?) ON CONFLICT(name) DO NOTHING";
    private static final String FIND_TAG_BY_NAME = "SELECT id FROM tags WHERE name = ?";
    private static final String FIND_ARTICLE = """
            SELECT
              a.id AS article_id,
              a.title,
              a.problem_description,
              a.environment,
              a.root_cause,
              a.troubleshooting_steps,
              a.verification_status,
              a.current_version,
              a.created_at,
              a.updated_at,
              c.id AS category_id,
              c.name AS category_name,
              u.id AS author_id,
              u.full_name AS author_full_name,
              u.username AS author_username,
              u.email AS author_email,
              u.password_hash AS author_password_hash,
              u.role AS author_role,
              u.is_active AS author_is_active
            FROM articles a
            JOIN categories c ON c.id = a.category_id
            JOIN users u ON u.id = a.author_id
            WHERE a.id = ?
            """;
    private static final String FIND_SOLUTIONS = """
            SELECT
              s.id AS solution_id,
              s.title,
              s.explanation,
              s.created_at,
              u.id AS created_by_id,
              u.full_name AS created_by_full_name,
              u.username AS created_by_username,
              u.email AS created_by_email,
              u.password_hash AS created_by_password_hash,
              u.role AS created_by_role,
              u.is_active AS created_by_is_active
            FROM solutions s
            JOIN users u ON u.id = s.created_by
            WHERE s.article_id = ?
            ORDER BY s.id
            """;
    private static final String FIND_SNIPPETS = """
            SELECT cs.id, cs.solution_id, cs.language, cs.code_text, cs.explanation
            FROM code_snippets cs
            JOIN solutions s ON s.id = cs.solution_id
            WHERE s.article_id = ?
            ORDER BY s.id, cs.id
            """;
    private static final String FIND_TAGS = """
            SELECT t.id, t.name
            FROM article_tags at
            JOIN tags t ON t.id = at.tag_id
            WHERE at.article_id = ?
            ORDER BY t.id
            """;
    private static final String FIND_CONTRIBUTORS = """
            SELECT u.id, u.full_name, u.username, u.email, u.password_hash, u.role, u.is_active
            FROM article_contributors ac
            JOIN users u ON u.id = ac.user_id
            WHERE ac.article_id = ?
            ORDER BY ac.first_contributed_at, u.id
            """;
    private static final String UPDATE_CONTENT = """
            UPDATE articles SET
              title = ?,
              problem_description = ?,
              environment = ?,
              root_cause = ?,
              troubleshooting_steps = ?,
              verification_status = ?,
              current_version = ?,
              updated_at = ?
            WHERE id = ?
            """;
    private static final String UPDATE_SOLUTION = """
            UPDATE solutions SET title = ?, explanation = ? WHERE id = ?
            """;
    private static final String UPDATE_VERIFICATION_STATUS =
            "UPDATE articles SET verification_status = ? WHERE id = ?";
    private static final String EXISTS_ARTICLE = "SELECT 1 FROM articles WHERE id = ?";
    private static final String EXISTS_SOLUTION = "SELECT 1 FROM solutions WHERE id = ?";
    private static final String FIND_SUMMARIES_BY_AUTHOR = """
            SELECT
              a.id,
              a.title,
              c.name AS technology,
              a.verification_status,
              AVG(r.score) AS average_rating,
              COUNT(r.id) AS rating_count,
              COALESCE(enc.encounter_count, 0) AS encounter_count
            FROM articles a
            JOIN categories c ON c.id = a.category_id
            LEFT JOIN ratings r ON r.article_id = a.id
            LEFT JOIN (
              SELECT article_id, COUNT(*) AS encounter_count
              FROM encounters
              GROUP BY article_id
            ) enc ON enc.article_id = a.id
            WHERE a.author_id = ?
            GROUP BY a.id, a.title, c.name, a.verification_status, enc.encounter_count
            ORDER BY a.id
            """;
    private static final String FIND_ALL_ADMIN_ITEMS = """
            SELECT
              a.id,
              a.title,
              c.name AS technology,
              a.verification_status,
              u.full_name AS author_name,
              a.current_version
            FROM articles a
            JOIN categories c ON c.id = a.category_id
            JOIN users u ON u.id = a.author_id
            ORDER BY a.id
            """;
    private static final String FIND_REVIEW_QUEUE = """
            SELECT
              a.id,
              a.title,
              c.name AS technology,
              u.full_name AS author_name,
              a.current_version,
              a.updated_at
            FROM articles a
            JOIN categories c ON c.id = a.category_id
            JOIN users u ON u.id = a.author_id
            WHERE a.verification_status = ?
            ORDER BY a.updated_at, a.id
            """;
    private static final int ACTIVE_FLAG = 1;
    private static final double RATING_SCALE = 10.0;

    private final SqlExecutor sqlExecutor;

    public SqliteArticleRepository(ConnectionProvider connectionProvider) {
        this.sqlExecutor = new SqlExecutor(Objects.requireNonNull(connectionProvider, "connectionProvider"));
    }

    @Override
    public int insert(Article article) {
        Article incoming = requireArticle(article);
        int articleId = insertArticleRow(incoming);
        insertSolutions(articleId, incoming.solutions());
        insertTags(articleId, incoming.tags());
        insertContributors(articleId, incoming);
        return articleId;
    }

    @Override
    public Optional<Article> findById(int articleId) {
        Optional<ArticleHeader> header = sqlExecutor.queryOne(
                FIND_ARTICLE, "The article could not be loaded.", this::mapHeader, articleId);
        if (header.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(assemble(header.orElseThrow()));
    }

    @Override
    public void updateContent(Article article) {
        Article incoming = requireArticle(article);
        int updatedRows = sqlExecutor.update(
                UPDATE_CONTENT,
                "The article could not be updated.",
                incoming.title(),
                incoming.problemDescription(),
                incoming.environment(),
                incoming.rootCause(),
                incoming.troubleshootingSteps(),
                incoming.status().name(),
                incoming.currentVersion(),
                storedTime(incoming.updatedAt()),
                incoming.id());
        requireUpdatedArticle(incoming.id(), updatedRows, "The article could not be updated.");
    }

    @Override
    public Solution addSolution(int articleId, Solution solution) {
        Solution incoming = requireSolution(solution);
        requireExistingArticle(articleId);
        return insertSolution(articleId, incoming);
    }

    @Override
    public CodeSnippet addSnippet(int solutionId, CodeSnippet snippet) {
        CodeSnippet incoming = requireSnippet(snippet);
        requireExistingSolution(solutionId);
        return insertSnippet(solutionId, incoming);
    }

    @Override
    public void updateSolution(Solution solution) {
        Solution incoming = requireSolution(solution);
        int updatedRows = sqlExecutor.update(
                UPDATE_SOLUTION,
                "The solution could not be updated.",
                incoming.title(),
                incoming.explanation(),
                incoming.id());
        requireUpdatedSolution(incoming.id(), updatedRows);
    }

    @Override
    public List<ArticleSummary> findByAuthor(int authorId) {
        return sqlExecutor.query(
                FIND_SUMMARIES_BY_AUTHOR, "Articles could not be loaded.", this::mapSummary, authorId);
    }

    @Override
    public List<AdminArticleItem> findAll() {
        return sqlExecutor.query(
                FIND_ALL_ADMIN_ITEMS, "Articles could not be loaded.", this::mapAdminArticleItem);
    }

    @Override
    public List<ReviewQueueItem> findUnverified() {
        return sqlExecutor.query(
                FIND_REVIEW_QUEUE,
                "Articles could not be loaded.",
                this::mapReviewQueueItem,
                VerificationStatus.UNVERIFIED.name());
    }

    @Override
    public void updateVerificationStatus(int articleId, VerificationStatus status) {
        VerificationStatus requiredStatus = requireStatus(status);
        int updatedRows = sqlExecutor.update(
                UPDATE_VERIFICATION_STATUS,
                "The article status could not be updated.",
                requiredStatus.name(),
                articleId);
        requireUpdatedArticle(articleId, updatedRows, "The article status could not be updated.");
    }

    private int insertArticleRow(Article article) {
        if (article.id() > 0) {
            sqlExecutor.update(
                    INSERT_ARTICLE_WITH_ID,
                    "The article could not be saved.",
                    article.id(),
                    article.title(),
                    article.category().id(),
                    article.problemDescription(),
                    article.environment(),
                    article.rootCause(),
                    article.troubleshootingSteps(),
                    article.status().name(),
                    article.author().id(),
                    article.currentVersion(),
                    storedTime(article.createdAt()),
                    storedTime(article.updatedAt()));
            return article.id();
        }
        return sqlExecutor.insertReturningId(
                INSERT_ARTICLE,
                "The article could not be saved.",
                article.title(),
                article.category().id(),
                article.problemDescription(),
                article.environment(),
                article.rootCause(),
                article.troubleshootingSteps(),
                article.status().name(),
                article.author().id(),
                article.currentVersion(),
                storedTime(article.createdAt()),
                storedTime(article.updatedAt()));
    }

    private void insertSolutions(int articleId, List<Solution> solutions) {
        for (Solution solution : solutions) {
            insertSolution(articleId, solution);
        }
    }

    private Solution insertSolution(int articleId, Solution solution) {
        int solutionId = sqlExecutor.insertReturningId(
                INSERT_SOLUTION,
                "The solution could not be saved.",
                articleId,
                solution.title(),
                solution.explanation(),
                solution.createdBy().id(),
                storedTime(solution.createdAt()));
        List<CodeSnippet> snippets = insertSnippets(solutionId, solution.snippets());
        return new Solution(
                solutionId,
                solution.title(),
                solution.explanation(),
                solution.createdBy(),
                solution.createdAt(),
                snippets);
    }

    private List<CodeSnippet> insertSnippets(int solutionId, List<CodeSnippet> snippets) {
        List<CodeSnippet> saved = new ArrayList<>();
        for (CodeSnippet snippet : snippets) {
            saved.add(insertSnippet(solutionId, snippet));
        }
        return List.copyOf(saved);
    }

    private CodeSnippet insertSnippet(int solutionId, CodeSnippet snippet) {
        int snippetId = sqlExecutor.insertReturningId(
                INSERT_SNIPPET,
                "The code snippet could not be saved.",
                solutionId,
                snippet.language(),
                snippet.codeText(),
                snippet.explanation());
        return new CodeSnippet(snippetId, snippet.language(), snippet.codeText(), snippet.explanation());
    }

    private void insertTags(int articleId, List<Tag> tags) {
        for (Tag tag : tags) {
            sqlExecutor.update(
                    INSERT_ARTICLE_TAG, "The article tag could not be saved.", articleId, resolveTagId(tag));
        }
    }

    private int resolveTagId(Tag tag) {
        if (tag.id() > 0) {
            return tag.id();
        }
        sqlExecutor.update(INSERT_TAG, "The tag could not be saved.", tag.name());
        return sqlExecutor
                .queryOne(
                        FIND_TAG_BY_NAME,
                        "The tag could not be loaded.",
                        resultSet -> resultSet.getInt("id"),
                        tag.name())
                .orElseThrow(() -> new DataAccessException("The tag could not be loaded."));
    }

    private void insertContributors(int articleId, Article article) {
        String contributedAt = storedTime(article.createdAt());
        for (User contributor : article.contributors()) {
            sqlExecutor.update(
                    INSERT_CONTRIBUTOR,
                    "The article contributor could not be saved.",
                    articleId,
                    contributor.id(),
                    contributedAt);
        }
    }

    private Article assemble(ArticleHeader header) {
        List<Solution> solutions = assembleSolutions(header.id());
        return new Article(
                header.id(),
                header.title(),
                header.category(),
                header.problemDescription(),
                header.environment(),
                header.rootCause(),
                header.troubleshootingSteps(),
                header.status(),
                header.author(),
                header.currentVersion(),
                header.createdAt(),
                header.updatedAt(),
                solutions,
                loadTags(header.id()),
                loadContributors(header.id()));
    }

    private List<Solution> assembleSolutions(int articleId) {
        List<SolutionRow> solutionRows = sqlExecutor.query(
                FIND_SOLUTIONS, "Article solutions could not be loaded.", this::mapSolutionRow, articleId);
        Map<Integer, List<CodeSnippet>> snippetsBySolutionId = loadSnippetsBySolutionId(articleId);
        List<Solution> solutions = new ArrayList<>();
        for (SolutionRow row : solutionRows) {
            solutions.add(row.toSolution(snippetsBySolutionId.getOrDefault(row.id(), List.of())));
        }
        return List.copyOf(solutions);
    }

    private Map<Integer, List<CodeSnippet>> loadSnippetsBySolutionId(int articleId) {
        List<SnippetRow> snippetRows = sqlExecutor.query(
                FIND_SNIPPETS, "Article snippets could not be loaded.", this::mapSnippetRow, articleId);
        Map<Integer, List<CodeSnippet>> snippetsBySolutionId = new LinkedHashMap<>();
        for (SnippetRow row : snippetRows) {
            snippetsBySolutionId
                    .computeIfAbsent(row.solutionId(), ignored -> new ArrayList<>())
                    .add(row.snippet());
        }
        return snippetsBySolutionId;
    }

    private List<Tag> loadTags(int articleId) {
        return sqlExecutor.query(FIND_TAGS, "Article tags could not be loaded.", this::mapTag, articleId);
    }

    private Set<User> loadContributors(int articleId) {
        List<User> contributors = sqlExecutor.query(
                FIND_CONTRIBUTORS, "Article contributors could not be loaded.", this::mapUser, articleId);
        return new LinkedHashSet<>(contributors);
    }

    private void requireUpdatedArticle(int articleId, int updatedRows, String failureMessage) {
        if (updatedRows == 1) {
            return;
        }
        if (updatedRows == 0) {
            requireExistingArticle(articleId);
            return;
        }
        throw new DataAccessException(failureMessage);
    }

    private void requireUpdatedSolution(int solutionId, int updatedRows) {
        if (updatedRows == 1) {
            return;
        }
        if (updatedRows == 0) {
            requireExistingSolution(solutionId);
            return;
        }
        throw new DataAccessException("The solution could not be updated.");
    }

    private void requireExistingArticle(int articleId) {
        if (!exists(EXISTS_ARTICLE, "The article could not be loaded.", articleId)) {
            throw new NotFoundException("Article " + articleId + " was not found.");
        }
    }

    private void requireExistingSolution(int solutionId) {
        if (!exists(EXISTS_SOLUTION, "The solution could not be loaded.", solutionId)) {
            throw new NotFoundException("Solution " + solutionId + " was not found.");
        }
    }

    private boolean exists(String sql, String failureMessage, int id) {
        return sqlExecutor.queryOne(sql, failureMessage, resultSet -> Boolean.TRUE, id).isPresent();
    }

    private ArticleHeader mapHeader(ResultSet resultSet) throws SQLException {
        return new ArticleHeader(
                resultSet.getInt("article_id"),
                resultSet.getString("title"),
                new Category(resultSet.getInt("category_id"), resultSet.getString("category_name")),
                resultSet.getString("problem_description"),
                resultSet.getString("environment"),
                resultSet.getString("root_cause"),
                resultSet.getString("troubleshooting_steps"),
                statusFrom(resultSet.getString("verification_status")),
                mapPrefixedUser(resultSet, "author_"),
                resultSet.getInt("current_version"),
                timeFrom(resultSet.getString("created_at")),
                timeFrom(resultSet.getString("updated_at")));
    }

    private SolutionRow mapSolutionRow(ResultSet resultSet) throws SQLException {
        return new SolutionRow(
                resultSet.getInt("solution_id"),
                resultSet.getString("title"),
                resultSet.getString("explanation"),
                mapPrefixedUser(resultSet, "created_by_"),
                timeFrom(resultSet.getString("created_at")));
    }

    private SnippetRow mapSnippetRow(ResultSet resultSet) throws SQLException {
        return new SnippetRow(
                resultSet.getInt("solution_id"),
                new CodeSnippet(
                        resultSet.getInt("id"),
                        resultSet.getString("language"),
                        resultSet.getString("code_text"),
                        resultSet.getString("explanation")));
    }

    private Tag mapTag(ResultSet resultSet) throws SQLException {
        return new Tag(resultSet.getInt("id"), resultSet.getString("name"));
    }

    private User mapUser(ResultSet resultSet) throws SQLException {
        return mapPrefixedUser(resultSet, "");
    }

    private User mapPrefixedUser(ResultSet resultSet, String prefix) throws SQLException {
        return new User(
                resultSet.getInt(prefix + "id"),
                resultSet.getString(prefix + "full_name"),
                resultSet.getString(prefix + "username"),
                resultSet.getString(prefix + "email"),
                resultSet.getString(prefix + "password_hash"),
                roleFrom(resultSet.getString(prefix + "role")),
                resultSet.getInt(prefix + "is_active") == ACTIVE_FLAG);
    }

    private AdminArticleItem mapAdminArticleItem(ResultSet resultSet) throws SQLException {
        return new AdminArticleItem(
                resultSet.getInt("id"),
                resultSet.getString("title"),
                resultSet.getString("technology"),
                statusFrom(resultSet.getString("verification_status")),
                resultSet.getString("author_name"),
                resultSet.getInt("current_version"));
    }

    private ReviewQueueItem mapReviewQueueItem(ResultSet resultSet) throws SQLException {
        return new ReviewQueueItem(
                resultSet.getInt("id"),
                resultSet.getString("title"),
                resultSet.getString("technology"),
                resultSet.getString("author_name"),
                resultSet.getInt("current_version"),
                timeFrom(resultSet.getString("updated_at")));
    }

    private ArticleSummary mapSummary(ResultSet resultSet) throws SQLException {
        int ratingCount = resultSet.getInt("rating_count");
        return new ArticleSummary(
                resultSet.getInt("id"),
                resultSet.getString("title"),
                resultSet.getString("technology"),
                statusFrom(resultSet.getString("verification_status")),
                averageRating(ratingCount, resultSet.getDouble("average_rating")),
                ratingCount,
                resultSet.getInt("encounter_count"));
    }

    private static Double averageRating(int ratingCount, double average) {
        if (ratingCount == 0) {
            return null;
        }
        return Math.round(average * RATING_SCALE) / RATING_SCALE;
    }

    private static String storedTime(LocalDateTime time) {
        return time.toString();
    }

    private static LocalDateTime timeFrom(String storedTime) {
        try {
            return LocalDateTime.parse(storedTime);
        } catch (DateTimeParseException | NullPointerException exception) {
            throw new DataAccessException("A stored article timestamp is invalid.", exception);
        }
    }

    private static VerificationStatus statusFrom(String storedStatus) {
        try {
            return VerificationStatus.valueOf(storedStatus);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new DataAccessException("A stored article status is invalid.", exception);
        }
    }

    private static Role roleFrom(String storedRole) {
        try {
            return Role.valueOf(storedRole);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new DataAccessException("A stored user role is invalid.", exception);
        }
    }

    private static Article requireArticle(Article article) {
        if (article == null) {
            throw new ValidationException("Article is required.");
        }
        return article;
    }

    private static Solution requireSolution(Solution solution) {
        if (solution == null) {
            throw new ValidationException("Solution is required.");
        }
        return solution;
    }

    private static CodeSnippet requireSnippet(CodeSnippet snippet) {
        if (snippet == null) {
            throw new ValidationException("Code snippet is required.");
        }
        return snippet;
    }

    private static VerificationStatus requireStatus(VerificationStatus status) {
        if (status == null) {
            throw new ValidationException("Verification status is required.");
        }
        return status;
    }

    private record ArticleHeader(
            int id,
            String title,
            Category category,
            String problemDescription,
            String environment,
            String rootCause,
            String troubleshootingSteps,
            VerificationStatus status,
            User author,
            int currentVersion,
            LocalDateTime createdAt,
            LocalDateTime updatedAt) {
    }

    private record SolutionRow(
            int id, String title, String explanation, User createdBy, LocalDateTime createdAt) {

        private Solution toSolution(List<CodeSnippet> snippets) {
            return new Solution(id, title, explanation, createdBy, createdAt, snippets);
        }
    }

    private record SnippetRow(int solutionId, CodeSnippet snippet) {
    }
}
