package com.devconnect.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RoleTest {

    @ParameterizedTest
    @CsvSource({
            "DEVELOPER, DEVELOPER, true",
            "DEVELOPER, REVIEWER, false",
            "DEVELOPER, ADMIN, false",
            "REVIEWER, DEVELOPER, true",
            "REVIEWER, REVIEWER, true",
            "REVIEWER, ADMIN, false",
            "ADMIN, DEVELOPER, false",
            "ADMIN, REVIEWER, false",
            "ADMIN, ADMIN, true"
    })
    void includesFollowsTheConfirmedPermissionMatrix(Role role, Role required, boolean expected) {
        boolean included = role.includes(required);

        assertEquals(expected, included);
    }

    @Test
    void reviewerIncludesDeveloperPermissions() {
        assertTrue(Role.REVIEWER.includes(Role.DEVELOPER));
    }

    @Test
    void developerDoesNotIncludeReviewerPermissions() {
        assertFalse(Role.DEVELOPER.includes(Role.REVIEWER));
    }

    @Test
    void adminDoesNotIncludeDeveloperOrReviewerArticlePermissions() {
        assertFalse(Role.ADMIN.includes(Role.DEVELOPER));
        assertFalse(Role.ADMIN.includes(Role.REVIEWER));
    }

    @Test
    void adminRetainsItsOwnAdministrationCapability() {
        assertTrue(Role.ADMIN.includes(Role.ADMIN));
        assertFalse(Role.DEVELOPER.includes(Role.ADMIN));
        assertFalse(Role.REVIEWER.includes(Role.ADMIN));
    }
}
