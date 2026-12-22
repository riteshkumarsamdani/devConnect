package com.devconnect.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.devconnect.exception.ValidationException;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

class SupportingDomainObjectsTest {

    @Test
    void articleVersionRejectsAMissingSnapshot() {
        assertThrows(
                ValidationException.class,
                () -> new ArticleVersion(
                        1,
                        10,
                        1,
                        " ",
                        "Clarified lock order",
                        DomainFixtures.developer(),
                        DomainFixtures.CREATED_AT));
    }

    @Test
    void verificationRejectsABlankNote() {
        assertThrows(
                ValidationException.class,
                () -> new Verification(
                        1,
                        10,
                        VerificationStatus.VERIFIED,
                        DomainFixtures.otherReviewer(),
                        " ",
                        DomainFixtures.CREATED_AT));
    }

    @Test
    void encounterStoresTheCalendarDay() {
        Encounter encounter = new Encounter(1, 10, DomainFixtures.developer(), LocalDate.of(2026, 12, 21));

        assertEquals(LocalDate.of(2026, 12, 21), encounter.encounteredOn());
    }

    @Test
    void encounterRejectsAMissingDate() {
        assertThrows(
                ValidationException.class,
                () -> new Encounter(1, 10, DomainFixtures.developer(), null));
    }

    @Test
    void articleVersionKeepsTheRecordedRevision() {
        ArticleVersion version = new ArticleVersion(
                1,
                10,
                1,
                "Title: Nightly batch deadlock",
                "Initial save",
                DomainFixtures.developer(),
                LocalDateTime.of(2026, 12, 21, 10, 0));

        assertEquals(1, version.versionNumber());
        assertEquals("Initial save", version.changeNote());
    }
}
