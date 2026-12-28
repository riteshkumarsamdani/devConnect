package com.devconnect.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Rating;
import com.devconnect.domain.User;
import com.devconnect.dto.RatingSummary;
import com.devconnect.repository.memory.InMemoryRatingRepository;
import com.devconnect.repository.memory.InMemoryStore;
import com.devconnect.repository.memory.InMemoryUserRepository;
import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class InMemoryRatingRepositoryTest {

    private static final LocalDateTime UPDATED_AT = LocalDateTime.of(2026, 12, 21, 11, 0);

    private InMemoryRatingRepository ratings;
    private User alice;
    private User bob;

    @BeforeEach
    void setUp() {
        InMemoryStore store = new InMemoryStore();
        InMemoryUserRepository users = new InMemoryUserRepository(store);
        ratings = new InMemoryRatingRepository(store);
        alice = users.save(RepositoryFixtures.unsavedAlice());
        bob = users.save(RepositoryFixtures.unsavedUser("bob", "bob@devconnect.local"));
    }

    @Test
    void summaryForReturnsNoneWhenTheArticleHasNoRatings() {
        RatingSummary summary = ratings.summaryFor(10);

        assertEquals(RatingSummary.none(), summary);
        assertEquals(0, summary.ratingCount());
        assertTrue(summary.averageScore().isEmpty());
    }

    @Test
    void summaryForRoundsTheAverageToOneDecimalPlace() {
        ratings.saveOrUpdate(new Rating(0, 10, alice, 4, UPDATED_AT));
        ratings.saveOrUpdate(new Rating(0, 10, bob, 5, UPDATED_AT));

        RatingSummary summary = ratings.summaryFor(10);

        assertEquals(2, summary.ratingCount());
        assertEquals(4.5, summary.averageScore().orElseThrow());
    }

    @Test
    void saveOrUpdateAssignsAnIdAndKeepsItWhenTheScoreChanges() {
        Rating saved = ratings.saveOrUpdate(new Rating(0, 10, alice, 3, UPDATED_AT));
        Rating updated = ratings.saveOrUpdate(new Rating(0, 10, alice, 5, UPDATED_AT.plusHours(1)));

        assertEquals(1, saved.id());
        assertEquals(saved.id(), updated.id());
        assertEquals(5, updated.score());
        assertEquals(1, ratings.summaryFor(10).ratingCount());
    }

    @Test
    void saveOrUpdateReplacesTheStoredScore() {
        ratings.saveOrUpdate(new Rating(0, 10, alice, 3, UPDATED_AT));

        ratings.saveOrUpdate(new Rating(0, 10, alice, 1, UPDATED_AT.plusHours(1)));

        assertEquals(1.0, ratings.summaryFor(10).averageScore().orElseThrow());
    }
}
