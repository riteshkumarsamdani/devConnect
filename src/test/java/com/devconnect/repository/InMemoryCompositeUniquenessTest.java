package com.devconnect.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.ArticleVersion;
import com.devconnect.domain.Encounter;
import com.devconnect.domain.Rating;
import com.devconnect.domain.User;
import com.devconnect.dto.RatingSummary;
import com.devconnect.exception.DuplicateException;
import com.devconnect.repository.memory.InMemoryArticleVersionRepository;
import com.devconnect.repository.memory.InMemoryContributorRepository;
import com.devconnect.repository.memory.InMemoryEncounterRepository;
import com.devconnect.repository.memory.InMemoryRatingRepository;
import com.devconnect.repository.memory.InMemoryStore;
import com.devconnect.repository.memory.InMemoryUserRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class InMemoryCompositeUniquenessTest {

    private static final LocalDate ENCOUNTERED_ON = LocalDate.of(2026, 12, 21);
    private static final LocalDateTime UPDATED_AT = LocalDateTime.of(2026, 12, 21, 11, 0);

    private InMemoryStore store;
    private User alice;
    private User bob;

    @BeforeEach
    void setUp() {
        store = new InMemoryStore();
        InMemoryUserRepository users = new InMemoryUserRepository(store);
        alice = users.save(RepositoryFixtures.unsavedAlice());
        bob = users.save(RepositoryFixtures.unsavedUser("bob", "bob@devconnect.local"));
    }

    @Test
    void articleVersionInsertRejectsADuplicateArticleAndVersionNumber() {
        InMemoryArticleVersionRepository versions = new InMemoryArticleVersionRepository(store);
        versions.insert(version(1, "Initial snapshot"));

        DuplicateException exception = assertThrows(
                DuplicateException.class,
                () -> versions.insert(version(1, "Conflicting snapshot")));

        assertEquals("Version 1 already exists for article 10.", exception.getMessage());
        assertEquals(1, versions.findByArticle(10).size());
    }

    @Test
    void contributorAddIfAbsentKeepsASingleRowForTheSameArticleAndUser() {
        InMemoryContributorRepository contributors = new InMemoryContributorRepository(store);

        contributors.addIfAbsent(10, bob.id());
        contributors.addIfAbsent(10, bob.id());

        assertEquals(1, contributors.findByArticle(10).size());
        assertEquals(bob, contributors.findByArticle(10).getFirst());
    }

    @Test
    void ratingSaveOrUpdateReplacesTheScoreForTheSameArticleAndUser() {
        InMemoryRatingRepository ratings = new InMemoryRatingRepository(store);
        ratings.saveOrUpdate(new Rating(0, 10, bob, 3, UPDATED_AT));

        Rating updated = ratings.saveOrUpdate(new Rating(0, 10, bob, 5, UPDATED_AT.plusHours(1)));
        RatingSummary summary = ratings.summaryFor(10);

        assertEquals(5, updated.score());
        assertEquals(1, summary.ratingCount());
        assertEquals(5.0, summary.averageScore().orElseThrow());
    }

    @Test
    void encounterAddIfAbsentIgnoresARepeatOnTheSameArticleUserAndDay() {
        InMemoryEncounterRepository encounters = new InMemoryEncounterRepository(store);
        Encounter first = new Encounter(0, 10, bob, ENCOUNTERED_ON);

        assertTrue(encounters.addIfAbsent(first));
        assertFalse(encounters.addIfAbsent(new Encounter(0, 10, bob, ENCOUNTERED_ON)));
        assertTrue(encounters.addIfAbsent(new Encounter(0, 10, bob, ENCOUNTERED_ON.plusDays(1))));
        assertEquals(2, encounters.countFor(10));
    }

    @Test
    void ratingAndEncounterIdsAreGeneratedForNewRows() {
        InMemoryRatingRepository ratings = new InMemoryRatingRepository(store);
        InMemoryEncounterRepository encounters = new InMemoryEncounterRepository(store);

        Rating savedRating = ratings.saveOrUpdate(new Rating(0, 10, alice, 4, UPDATED_AT));
        encounters.addIfAbsent(new Encounter(0, 10, bob, ENCOUNTERED_ON));

        assertEquals(1, savedRating.id());
        assertEquals(1, encounters.countFor(10));
    }

    private ArticleVersion version(int versionNumber, String snapshot) {
        return new ArticleVersion(0, 10, versionNumber, snapshot, "Clarified lock order", alice, RepositoryFixtures.CREATED_AT);
    }
}
