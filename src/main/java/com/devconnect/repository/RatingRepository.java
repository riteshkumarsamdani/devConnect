package com.devconnect.repository;

import com.devconnect.domain.Rating;
import com.devconnect.dto.RatingSummary;

public interface RatingRepository {

    Rating saveOrUpdate(Rating rating);

    RatingSummary summaryFor(int articleId);
}
