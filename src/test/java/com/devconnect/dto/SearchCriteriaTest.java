package com.devconnect.dto;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.VerificationStatus;

import org.junit.jupiter.api.Test;

class SearchCriteriaTest {

    @Test
    void hasAnyCriterionIsFalseWhenEveryFieldIsEmpty() {
        SearchCriteria criteria = new SearchCriteria("  ", null, "", null);

        assertFalse(criteria.hasAnyCriterion());
    }

    @Test
    void hasAnyCriterionIsTrueWhenAKeywordOrFilterIsPresent() {
        assertTrue(new SearchCriteria("deadlock", null, null, null).hasAnyCriterion());
        assertTrue(new SearchCriteria(null, 1, null, null).hasAnyCriterion());
        assertTrue(new SearchCriteria(null, null, "batch", null).hasAnyCriterion());
        assertTrue(new SearchCriteria(null, null, null, VerificationStatus.VERIFIED).hasAnyCriterion());
    }
}
