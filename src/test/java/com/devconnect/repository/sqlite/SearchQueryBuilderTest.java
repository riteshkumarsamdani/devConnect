package com.devconnect.repository.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.SearchCriteria;
import com.devconnect.exception.ValidationException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class SearchQueryBuilderTest {

    @Test
    void keywordOnlyBuildsParenthesizedNineClauseQuery() {
        SearchQueryBuilder.BuiltQuery query =
                SearchQueryBuilder.build(new SearchCriteria("deadlock", null, null, null));

        assertEquals(Collections.nCopies(9, "%deadlock%"), query.parameters());
        assertTrue(query.sql().contains("(LOWER(a.title) LIKE ? ESCAPE '\\'"));
        assertTrue(query.sql().contains("OR LOWER(t.name) LIKE ? ESCAPE '\\')"));
        assertFalse(query.sql().contains("a.category_id = ?"));
        assertFalse(query.sql().contains("EXISTS"));
        assertFalse(query.sql().contains("a.verification_status = ?"));
        assertTrue(query.sql().endsWith("ORDER BY a.id"));
    }

    @Test
    void categoryOnlyBuildsSingleCategoryClause() {
        SearchQueryBuilder.BuiltQuery query =
                SearchQueryBuilder.build(new SearchCriteria(null, 3, null, null));

        assertEquals(List.of(3), query.parameters());
        assertTrue(query.sql().contains("a.category_id = ?"));
        assertFalse(query.sql().contains("LIKE"));
        assertFalse(query.sql().contains("EXISTS"));
        assertFalse(query.sql().contains("a.verification_status = ?"));
    }

    @Test
    void tagOnlyBuildsNormalizedExistsClause() {
        SearchQueryBuilder.BuiltQuery query =
                SearchQueryBuilder.build(new SearchCriteria(null, null, " CMake ", null));

        assertEquals(List.of("cmake"), query.parameters());
        assertTrue(query.sql().contains("EXISTS"));
        assertTrue(query.sql().contains("LOWER(ft.name) = ?"));
        assertFalse(query.sql().contains("LIKE"));
    }

    @Test
    void statusOnlyBuildsStatusClause() {
        SearchQueryBuilder.BuiltQuery query = SearchQueryBuilder.build(
                new SearchCriteria(null, null, null, VerificationStatus.VERIFIED));

        assertEquals(List.of("VERIFIED"), query.parameters());
        assertTrue(query.sql().contains("a.verification_status = ?"));
    }

    @Test
    void allFiltersCombinedAppendsAndClausesInExactParameterOrder() {
        SearchQueryBuilder.BuiltQuery query = SearchQueryBuilder.build(
                new SearchCriteria("deadlock", 2, " Batch ", VerificationStatus.VERIFIED));

        List<Object> expectedParameters = new ArrayList<>(Collections.nCopies(9, "%deadlock%"));
        expectedParameters.add(2);
        expectedParameters.add("batch");
        expectedParameters.add("VERIFIED");
        assertEquals(expectedParameters, query.parameters());
        assertTrue(query.sql().contains(" AND a.category_id = ? AND "));
        assertTrue(query.sql().contains(" AND a.verification_status = ?"));
        assertTrue(query.sql().contains("EXISTS"));
    }

    @Test
    void emptyCriteriaThrowsValidationException() {
        ValidationException blankCriteria = assertThrows(
                ValidationException.class,
                () -> SearchQueryBuilder.build(new SearchCriteria("  ", null, " ", null)));
        ValidationException nullCriteria =
                assertThrows(ValidationException.class, () -> SearchQueryBuilder.build(null));

        assertEquals(SearchQueryBuilder.EMPTY_CRITERIA_MESSAGE, blankCriteria.getMessage());
        assertEquals(SearchQueryBuilder.EMPTY_CRITERIA_MESSAGE, nullCriteria.getMessage());
    }
}
