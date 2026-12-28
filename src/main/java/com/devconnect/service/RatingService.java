package com.devconnect.service;

import com.devconnect.domain.Article;
import com.devconnect.domain.Rating;
import com.devconnect.domain.User;
import com.devconnect.dto.RatingSummary;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.ArticleRepository;
import com.devconnect.repository.RatingRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Records a 1-5 usefulness score for someone else's article and returns the updated summary.
 * Authors cannot rate their own articles; administrators cannot rate at all.
 */
public final class RatingService {

    static final String SCORE_RANGE_MESSAGE = "Score must be a whole number from 1 to 5";
    static final String SELF_RATING_REFUSED = "You cannot rate your own article";

    private final AccessPolicy accessPolicy;
    private final ArticleRepository articles;
    private final RatingRepository ratings;
    private final Clock clock;

    public RatingService(
            AccessPolicy accessPolicy, ArticleRepository articles, RatingRepository ratings, Clock clock) {
        this.accessPolicy = Objects.requireNonNull(accessPolicy, "accessPolicy");
        this.articles = Objects.requireNonNull(articles, "articles");
        this.ratings = Objects.requireNonNull(ratings, "ratings");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public RatingSummary rate(int articleId, User actor, int score) {
        accessPolicy.requireAuthor(actor);
        if (score < Rating.MIN_SCORE || score > Rating.MAX_SCORE) {
            throw new ValidationException(SCORE_RANGE_MESSAGE);
        }
        Article article = articles.findById(articleId)
                .orElseThrow(() -> new NotFoundException("Article " + articleId + " was not found."));
        if (!article.canBeRatedBy(actor)) {
            throw new ValidationException(SELF_RATING_REFUSED);
        }
        ratings.saveOrUpdate(new Rating(0, article.id(), actor, score, LocalDateTime.now(clock)));
        return ratings.summaryFor(article.id());
    }
}
