package com.devconnect.service;

import com.devconnect.domain.User;
import com.devconnect.dto.KnowledgeBaseSummary;
import com.devconnect.repository.ReportRepository;
import java.util.Objects;

/**
 * Loads the knowledge-base summary for reviewers and administrators.
 */
public final class ReportService {

    static final int TOP_ENCOUNTERED_LIMIT = 5;

    private final AccessPolicy accessPolicy;
    private final ReportRepository reports;

    public ReportService(AccessPolicy accessPolicy, ReportRepository reports) {
        this.accessPolicy = Objects.requireNonNull(accessPolicy, "accessPolicy");
        this.reports = Objects.requireNonNull(reports, "reports");
    }

    public KnowledgeBaseSummary knowledgeBaseSummary(User actor) {
        accessPolicy.requireReviewerOrAdmin(actor);
        return reports.summarize(TOP_ENCOUNTERED_LIMIT);
    }
}
