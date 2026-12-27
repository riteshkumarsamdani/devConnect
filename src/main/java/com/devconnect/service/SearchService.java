package com.devconnect.service;

import com.devconnect.domain.User;
import com.devconnect.dto.ArticleSummary;
import com.devconnect.dto.SearchCriteria;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.SearchRepository;
import java.util.List;
import java.util.Objects;

/**
 * Authorizes keyword search and refuses an empty request before any repository query.
 */
public final class SearchService {

    static final String EMPTY_CRITERIA_MESSAGE = "Enter a keyword or choose a filter";

    private final AccessPolicy accessPolicy;
    private final SearchRepository searches;

    public SearchService(AccessPolicy accessPolicy, SearchRepository searches) {
        this.accessPolicy = Objects.requireNonNull(accessPolicy, "accessPolicy");
        this.searches = Objects.requireNonNull(searches, "searches");
    }

    public List<ArticleSummary> search(User actor, SearchCriteria criteria) {
        accessPolicy.requireAuthor(actor);
        if (criteria == null || !criteria.hasAnyCriterion()) {
            throw new ValidationException(EMPTY_CRITERIA_MESSAGE);
        }
        return searches.search(criteria);
    }
}
