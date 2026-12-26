package com.devconnect.cli;

import com.devconnect.domain.User;
import com.devconnect.dto.KnowledgeBaseSummary;
import com.devconnect.dto.KnowledgeBaseSummary.CategoryCount;
import com.devconnect.dto.KnowledgeBaseSummary.TopEncounteredArticle;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.ValidationException;
import com.devconnect.service.ReportService;
import java.util.List;
import java.util.Objects;

/**
 * Prints the knowledge-base summary for a reviewer or administrator and returns to the caller menu.
 */
public final class SummaryFlow {

    static final String HEADING = "Knowledge-base summary";
    static final String BY_TECHNOLOGY_HEADING = "By technology:";
    static final String TOP_HEADING = "Top 5 frequently encountered problems:";
    static final String NO_CATEGORIES_MESSAGE = "None";
    static final String NO_ENCOUNTERS_MESSAGE = "No encounters logged";

    private final ConsoleIO console;
    private final ReportService reportService;

    public SummaryFlow(ConsoleIO console, ReportService reportService) {
        this.console = Objects.requireNonNull(console, "console");
        this.reportService = Objects.requireNonNull(reportService, "reportService");
    }

    public void run(User signedInUser) {
        try {
            KnowledgeBaseSummary summary = reportService.knowledgeBaseSummary(signedInUser);
            printSummary(summary);
        } catch (AuthorizationException | ValidationException | DataAccessException failure) {
            console.print(failure.getMessage());
            console.print("");
        }
    }

    private void printSummary(KnowledgeBaseSummary summary) {
        console.print(HEADING);
        console.print("Total articles: " + summary.totalArticles());
        console.print("Verified: " + summary.verifiedCount());
        console.print("Unverified: " + summary.unverifiedCount());
        console.print("");
        console.print(BY_TECHNOLOGY_HEADING);
        printCategoryCounts(summary.countsByCategory());
        console.print("");
        console.print(TOP_HEADING);
        printTopEncountered(summary.topEncountered());
        console.print("");
    }

    private void printCategoryCounts(List<CategoryCount> countsByCategory) {
        if (countsByCategory.isEmpty()) {
            console.print(NO_CATEGORIES_MESSAGE);
            return;
        }
        for (CategoryCount count : countsByCategory) {
            console.print(count.technology() + ": " + count.articleCount());
        }
    }

    private void printTopEncountered(List<TopEncounteredArticle> topEncountered) {
        if (topEncountered.isEmpty()) {
            console.print(NO_ENCOUNTERS_MESSAGE);
            return;
        }
        int rank = 1;
        for (TopEncounteredArticle article : topEncountered) {
            console.print(rank
                    + ". "
                    + article.title()
                    + " | "
                    + article.technology()
                    + " | "
                    + article.encounterCount()
                    + " encounter(s)");
            rank++;
        }
    }
}
