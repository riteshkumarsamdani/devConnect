package com.devconnect.repository.sqlite;

import com.devconnect.domain.Tag;
import com.devconnect.dto.SearchCriteria;
import com.devconnect.exception.ValidationException;
import java.util.ArrayList;
import java.util.List;

final class SearchQueryBuilder {

    static final String EMPTY_CRITERIA_MESSAGE = "Enter a keyword or choose a filter";
    private static final int KEYWORD_CLAUSE_COUNT = 9;
    private static final String BASE_QUERY = """
            SELECT DISTINCT
              a.id,
              a.title,
              c.name AS technology,
              a.verification_status,
              (SELECT AVG(r.score) FROM ratings r WHERE r.article_id = a.id) AS average_rating,
              (SELECT COUNT(*) FROM ratings r WHERE r.article_id = a.id) AS rating_count,
              (SELECT COUNT(*) FROM encounters e WHERE e.article_id = a.id) AS encounter_count
            FROM articles a
            JOIN categories c ON c.id = a.category_id
            LEFT JOIN solutions s ON s.article_id = a.id
            LEFT JOIN code_snippets cs ON cs.solution_id = s.id
            LEFT JOIN article_tags at ON at.article_id = a.id
            LEFT JOIN tags t ON t.id = at.tag_id
            """;
    private static final String KEYWORD_CLAUSE = """
            (LOWER(a.title) LIKE ? ESCAPE '\\'
             OR LOWER(a.problem_description) LIKE ? ESCAPE '\\'
             OR LOWER(a.environment) LIKE ? ESCAPE '\\'
             OR LOWER(a.root_cause) LIKE ? ESCAPE '\\'
             OR LOWER(a.troubleshooting_steps) LIKE ? ESCAPE '\\'
             OR LOWER(s.title) LIKE ? ESCAPE '\\'
             OR LOWER(s.explanation) LIKE ? ESCAPE '\\'
             OR LOWER(cs.explanation) LIKE ? ESCAPE '\\'
             OR LOWER(t.name) LIKE ? ESCAPE '\\')
            """;
    private static final String CATEGORY_CLAUSE = "a.category_id = ?";
    private static final String TAG_EXISTS_CLAUSE = """
            EXISTS (
              SELECT 1
              FROM article_tags fat
              JOIN tags ft ON ft.id = fat.tag_id
              WHERE fat.article_id = a.id
                AND LOWER(ft.name) = ?
            )
            """;
    private static final String STATUS_CLAUSE = "a.verification_status = ?";

    private SearchQueryBuilder() {
    }

    static BuiltQuery build(SearchCriteria criteria) {
        if (criteria == null || !criteria.hasAnyCriterion()) {
            throw new ValidationException(EMPTY_CRITERIA_MESSAGE);
        }
        List<String> clauses = new ArrayList<>();
        List<Object> parameters = new ArrayList<>();
        appendKeyword(criteria, clauses, parameters);
        appendCategory(criteria, clauses, parameters);
        appendTag(criteria, clauses, parameters);
        appendStatus(criteria, clauses, parameters);
        String sql = BASE_QUERY + " WHERE " + String.join(" AND ", clauses) + " ORDER BY a.id";
        return new BuiltQuery(sql, List.copyOf(parameters));
    }

    private static void appendKeyword(
            SearchCriteria criteria, List<String> clauses, List<Object> parameters) {
        if (!hasText(criteria.keyword())) {
            return;
        }
        clauses.add(KEYWORD_CLAUSE.strip());
        String pattern = LikePattern.contains(criteria.keyword());
        for (int index = 0; index < KEYWORD_CLAUSE_COUNT; index++) {
            parameters.add(pattern);
        }
    }

    private static void appendCategory(
            SearchCriteria criteria, List<String> clauses, List<Object> parameters) {
        if (criteria.categoryId() == null) {
            return;
        }
        clauses.add(CATEGORY_CLAUSE);
        parameters.add(criteria.categoryId());
    }

    private static void appendTag(SearchCriteria criteria, List<String> clauses, List<Object> parameters) {
        if (!hasText(criteria.tag())) {
            return;
        }
        clauses.add(TAG_EXISTS_CLAUSE.strip());
        parameters.add(Tag.normalize(criteria.tag()));
    }

    private static void appendStatus(
            SearchCriteria criteria, List<String> clauses, List<Object> parameters) {
        if (criteria.status() == null) {
            return;
        }
        clauses.add(STATUS_CLAUSE);
        parameters.add(criteria.status().name());
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    record BuiltQuery(String sql, List<Object> parameters) {
    }
}
