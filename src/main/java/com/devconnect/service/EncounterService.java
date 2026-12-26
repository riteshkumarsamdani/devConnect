package com.devconnect.service;

import com.devconnect.domain.Article;
import com.devconnect.domain.Encounter;
import com.devconnect.domain.User;
import com.devconnect.exception.NotFoundException;
import com.devconnect.repository.ArticleRepository;
import com.devconnect.repository.EncounterRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Logs that a developer or reviewer hit a documented problem on the current calendar day.
 * Authors may log encounters on their own articles; administrators cannot log encounters.
 */
public final class EncounterService {

    private final AccessPolicy accessPolicy;
    private final ArticleRepository articles;
    private final EncounterRepository encounters;
    private final Clock clock;

    public EncounterService(
            AccessPolicy accessPolicy,
            ArticleRepository articles,
            EncounterRepository encounters,
            Clock clock) {
        this.accessPolicy = Objects.requireNonNull(accessPolicy, "accessPolicy");
        this.articles = Objects.requireNonNull(articles, "articles");
        this.encounters = Objects.requireNonNull(encounters, "encounters");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public boolean logEncounter(int articleId, User actor) {
        accessPolicy.requireAuthor(actor);
        Article article = articles.findById(articleId)
                .orElseThrow(() -> new NotFoundException("Article " + articleId + " was not found."));
        LocalDate encounteredOn = LocalDate.now(clock);
        return encounters.addIfAbsent(new Encounter(0, article.id(), actor, encounteredOn));
    }
}
