package com.devconnect.repository.memory;

import com.devconnect.domain.Rating;
import com.devconnect.domain.User;
import com.devconnect.dto.RatingSummary;
import com.devconnect.exception.DuplicateException;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.RatingRepository;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;

public final class InMemoryRatingRepository implements RatingRepository {

    private final InMemoryStore store;

    public InMemoryRatingRepository() {
        this(new InMemoryStore());
    }

    public InMemoryRatingRepository(InMemoryStore store) {
        this.store = Objects.requireNonNull(store, "store");
    }

    @Override
    public Rating saveOrUpdate(Rating rating) {
        Rating incoming = requireRating(rating);
        Optional<Rating> existing = findByArticleAndUser(incoming.articleId(), incoming.user().id());
        if (existing.isPresent()) {
            Rating updated = copyOf(
                    existing.get().id(),
                    incoming.articleId(),
                    incoming.user(),
                    incoming.score(),
                    incoming.updatedAt());
            store.ratings.put(updated.id(), updated);
            return copyOf(updated);
        }
        if (incoming.id() > 0 && store.ratings.containsKey(incoming.id())) {
            throw new DuplicateException("Rating id " + incoming.id() + " is already in use.");
        }
        Rating saved = copyOf(
                store.ratingIds.assign(incoming.id()),
                incoming.articleId(),
                incoming.user(),
                incoming.score(),
                incoming.updatedAt());
        store.ratings.put(saved.id(), saved);
        return copyOf(saved);
    }

    @Override
    public RatingSummary summaryFor(int articleId) {
        return MemoryArticles.ratingSummary(store, articleId);
    }

    private Optional<Rating> findByArticleAndUser(int articleId, int userId) {
        return store.ratings.values().stream()
                .filter(rating -> rating.articleId() == articleId && rating.user().id() == userId)
                .findFirst();
    }

    private static Rating copyOf(Rating rating) {
        return copyOf(rating.id(), rating.articleId(), rating.user(), rating.score(), rating.updatedAt());
    }

    private static Rating copyOf(int id, int articleId, User user, int score, LocalDateTime updatedAt) {
        return new Rating(id, articleId, user, score, updatedAt);
    }

    private static Rating requireRating(Rating rating) {
        if (rating == null) {
            throw new ValidationException("Rating is required.");
        }
        return rating;
    }
}
