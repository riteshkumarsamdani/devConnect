package com.devconnect.repository;

import com.devconnect.domain.Encounter;
import com.devconnect.dto.ArticleSummary;
import java.util.List;

public interface EncounterRepository {

    boolean addIfAbsent(Encounter encounter);

    int countFor(int articleId);

    List<ArticleSummary> frequentProblems();

    List<ArticleSummary> frequentProblemsInCategory(int categoryId);
}
