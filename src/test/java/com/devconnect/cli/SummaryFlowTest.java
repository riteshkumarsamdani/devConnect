package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.dto.KnowledgeBaseSummary;
import com.devconnect.dto.KnowledgeBaseSummary.CategoryCount;
import com.devconnect.dto.KnowledgeBaseSummary.TopEncounteredArticle;
import com.devconnect.exception.DataAccessException;
import com.devconnect.repository.ReportRepository;
import com.devconnect.service.AccessPolicy;
import com.devconnect.service.ArticleCreationFixtures;
import com.devconnect.service.ReportService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SummaryFlowTest {

    private User reviewer;
    private User developer;

    @BeforeEach
    void setUp() {
        reviewer = ArticleCreationFixtures.user(2, "rita", Role.REVIEWER);
        developer = ArticleCreationFixtures.user(1, "alice", Role.DEVELOPER);
    }

    @Test
    void printsTotalsTechnologyCountsAndTopFiveWithSingularAndPluralEncounterLabels() {
        ScriptedConsoleIO console = new ScriptedConsoleIO();
        SummaryFlow flow = summaryFlow(console, populatedSummary());

        flow.run(reviewer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(SummaryFlow.HEADING));
        assertTrue(printed.contains("Total articles: 3"));
        assertTrue(printed.contains("Verified: 1"));
        assertTrue(printed.contains("Unverified: 2"));
        assertTrue(printed.contains(SummaryFlow.BY_TECHNOLOGY_HEADING));
        assertTrue(printed.contains("Java: 1"));
        assertTrue(printed.contains("SQL: 2"));
        assertTrue(printed.contains(SummaryFlow.TOP_HEADING));
        assertTrue(printed.contains("1. Nightly batch deadlock | SQL | 3 encounter(s)"));
        assertTrue(printed.contains("2. Alpha leak | Java | 1 encounter(s)"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void emptyDatabasePrintsZerosAndNoEncountersLogged() {
        KnowledgeBaseSummary empty = new KnowledgeBaseSummary(
                0,
                0,
                0,
                List.of(new CategoryCount("Java", 0), new CategoryCount("SQL", 0)),
                List.of());
        ScriptedConsoleIO console = new ScriptedConsoleIO();
        SummaryFlow flow = summaryFlow(console, empty);

        flow.run(reviewer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(SummaryFlow.HEADING));
        assertTrue(printed.contains("Total articles: 0"));
        assertTrue(printed.contains("Verified: 0"));
        assertTrue(printed.contains("Unverified: 0"));
        assertTrue(printed.contains("Java: 0"));
        assertTrue(printed.contains("SQL: 0"));
        assertTrue(printed.contains(SummaryFlow.TOP_HEADING));
        assertTrue(printed.contains(SummaryFlow.NO_ENCOUNTERS_MESSAGE));
        assertFalse(printed.contains(SummaryFlow.NO_CATEGORIES_MESSAGE));
    }

    @Test
    void emptyCategoriesListPrintsNoneUnderByTechnology() {
        KnowledgeBaseSummary emptyCategories =
                new KnowledgeBaseSummary(0, 0, 0, List.of(), List.of());
        ScriptedConsoleIO console = new ScriptedConsoleIO();
        SummaryFlow flow = summaryFlow(console, emptyCategories);

        flow.run(reviewer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(SummaryFlow.BY_TECHNOLOGY_HEADING));
        assertTrue(printed.contains(SummaryFlow.NO_CATEGORIES_MESSAGE));
        assertTrue(printed.contains(SummaryFlow.NO_ENCOUNTERS_MESSAGE));
    }

    @Test
    void developerPrintsPermissionMessageWithoutSummaryOrStackTrace() {
        ScriptedConsoleIO console = new ScriptedConsoleIO();
        SummaryFlow flow = summaryFlow(console, populatedSummary());

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Reviewer or admin permission is required."));
        assertFalse(printed.contains(SummaryFlow.HEADING));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void dataAccessFailurePrintsMessageWithoutStackTrace() {
        ScriptedConsoleIO console = new ScriptedConsoleIO();
        ReportService reportService = new ReportService(new AccessPolicy(), new FailingReportRepository());
        SummaryFlow flow = new SummaryFlow(console, reportService);

        flow.run(reviewer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("The knowledge-base summary could not be loaded."));
        assertFalse(printed.contains(SummaryFlow.HEADING));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    private static SummaryFlow summaryFlow(ScriptedConsoleIO console, KnowledgeBaseSummary summary) {
        ReportService reportService =
                new ReportService(new AccessPolicy(), new FixedReportRepository(summary));
        return new SummaryFlow(console, reportService);
    }

    private static KnowledgeBaseSummary populatedSummary() {
        return new KnowledgeBaseSummary(
                3,
                1,
                2,
                List.of(new CategoryCount("Java", 1), new CategoryCount("SQL", 2)),
                List.of(
                        new TopEncounteredArticle(1, "Nightly batch deadlock", "SQL", 3),
                        new TopEncounteredArticle(2, "Alpha leak", "Java", 1)));
    }

    private static final class FixedReportRepository implements ReportRepository {

        private final KnowledgeBaseSummary summary;

        private FixedReportRepository(KnowledgeBaseSummary summary) {
            this.summary = summary;
        }

        @Override
        public KnowledgeBaseSummary summarize(int topLimit) {
            return summary;
        }
    }

    private static final class FailingReportRepository implements ReportRepository {

        @Override
        public KnowledgeBaseSummary summarize(int topLimit) {
            throw new DataAccessException("The knowledge-base summary could not be loaded.");
        }
    }
}
