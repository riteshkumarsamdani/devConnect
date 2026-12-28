package com.devconnect.repository;

import com.devconnect.dto.KnowledgeBaseSummary;

/**
 * Loads knowledge-base totals, category coverage, and the most frequently encountered articles.
 */
public interface ReportRepository {

    KnowledgeBaseSummary summarize(int topLimit);
}
