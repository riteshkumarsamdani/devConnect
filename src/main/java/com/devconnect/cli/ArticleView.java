package com.devconnect.cli;

import com.devconnect.domain.Article;
import com.devconnect.domain.ArticleVersion;
import com.devconnect.domain.CodeSnippet;
import com.devconnect.domain.Solution;
import com.devconnect.domain.Tag;
import com.devconnect.domain.Verification;
import com.devconnect.dto.ArticleDetails;
import com.devconnect.dto.RatingSummary;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Renders an opened article as console text. Presentation only; no input or output is performed here.
 */
public final class ArticleView {

    static final String NONE = "None";
    static final String NOT_SPECIFIED = "Not specified";
    static final String NO_RATINGS = "No ratings yet";
    static final String NO_VERIFICATION = "No verification record yet.";
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final String CURRENT_VERSION_SUFFIX = " (current)";
    private static final String HEADER_DIVIDER = "========================================";
    private static final String SECTION_DIVIDER = "----------------------------------------";
    private static final String SOLUTION_INDENT = "   ";
    private static final String SNIPPET_INDENT = "     ";
    private static final String SNIPPET_CODE_PREFIX = "     | ";

    public String render(ArticleDetails details) {
        ArticleDetails required = Objects.requireNonNull(details, "details");
        StringBuilder output = new StringBuilder();
        appendHeader(output, required.article());
        appendMetadata(output, required);
        appendNarrative(output, required.article());
        appendSolutions(output, required.article().solutions());
        appendVerification(output, required.latestVerification());
        appendVersions(output, required);
        return output.toString().stripTrailing();
    }

    private static void appendHeader(StringBuilder output, Article article) {
        appendLine(output, HEADER_DIVIDER);
        appendLine(output, "Article #" + article.id() + ": " + article.title());
        appendLine(output, HEADER_DIVIDER);
    }

    private static void appendMetadata(StringBuilder output, ArticleDetails details) {
        Article article = details.article();
        appendLine(output, "Technology: " + article.category().name());
        appendLine(output, "Version: " + article.currentVersion());
        appendLine(output, "Status: " + article.status());
        appendLine(output, "Author: " + details.authorName());
        appendLine(output, "Contributors: " + joinedOrNone(details.contributorNames()));
        appendLine(output, "Tags: " + tagNamesOrNone(article.tags()));
        appendLine(output, "Rating: " + formatRating(details.ratingSummary()));
        appendLine(output, "Encounters: " + details.encounterCount());
        appendLine(output, "Created: " + format(article.createdAt()));
        appendLine(output, "Updated: " + format(article.updatedAt()));
        appendBlank(output);
    }

    private static void appendNarrative(StringBuilder output, Article article) {
        appendLine(output, SECTION_DIVIDER);
        appendSection(output, "Problem", article.problemDescription());
        appendSection(output, "Environment", specifiedOrDefault(article.environment()));
        appendSection(output, "Root cause", specifiedOrDefault(article.rootCause()));
        appendSection(output, "Troubleshooting steps", article.troubleshootingSteps());
    }

    private static void appendSolutions(StringBuilder output, List<Solution> solutions) {
        appendLine(output, SECTION_DIVIDER);
        appendLine(output, "Solutions:");
        appendBlank(output);
        for (int index = 0; index < solutions.size(); index++) {
            if (index > 0) {
                appendBlank(output);
            }
            appendSolution(output, index + 1, solutions.get(index));
        }
        appendBlank(output);
    }

    private static void appendSolution(StringBuilder output, int number, Solution solution) {
        appendLine(output, number + ". " + solution.title());
        appendLine(output, SOLUTION_INDENT + solution.explanation());
        List<CodeSnippet> snippets = solution.snippets();
        for (int index = 0; index < snippets.size(); index++) {
            if (index > 0) {
                appendBlank(output);
            }
            appendSnippet(output, snippets.get(index));
        }
    }

    private static void appendSnippet(StringBuilder output, CodeSnippet snippet) {
        appendLine(output, SOLUTION_INDENT + "Snippet (" + snippet.language() + "):");
        for (String codeLine : snippet.codeText().split("\\R", -1)) {
            appendLine(output, SNIPPET_CODE_PREFIX + codeLine);
        }
        if (!snippet.explanation().isBlank()) {
            appendLine(output, SNIPPET_INDENT + snippet.explanation());
        }
    }

    private static void appendVerification(StringBuilder output, Optional<Verification> latestVerification) {
        appendLine(output, SECTION_DIVIDER);
        appendLine(output, "Verification:");
        if (latestVerification.isEmpty()) {
            appendLine(output, NO_VERIFICATION);
            appendBlank(output);
            return;
        }
        Verification verification = latestVerification.orElseThrow();
        appendLine(output, "Decision: " + verification.status());
        appendLine(output, "Reviewer: " + verification.reviewer().fullName());
        appendLine(output, "Reviewed at: " + format(verification.reviewedAt()));
        appendLine(output, "Note: " + verification.note());
        appendBlank(output);
    }

    private static void appendVersions(StringBuilder output, ArticleDetails details) {
        appendLine(output, SECTION_DIVIDER);
        appendLine(output, "Versions:");
        int currentVersion = details.article().currentVersion();
        boolean currentAlreadyListed = false;
        for (ArticleVersion version : details.versions()) {
            appendLine(output, historyRow(version));
            if (version.versionNumber() == currentVersion) {
                currentAlreadyListed = true;
            }
        }
        if (!currentAlreadyListed) {
            appendLine(output, "v" + currentVersion + CURRENT_VERSION_SUFFIX);
        }
    }

    private static String historyRow(ArticleVersion version) {
        return "v" + version.versionNumber()
                + " | " + format(version.savedAt())
                + " | " + version.editor().fullName()
                + " | " + version.changeNote();
    }

    private static void appendSection(StringBuilder output, String heading, String body) {
        appendLine(output, heading + ":");
        appendLine(output, body);
        appendBlank(output);
    }

    private static String formatRating(RatingSummary summary) {
        if (summary.ratingCount() == 0) {
            return NO_RATINGS;
        }
        String formattedAverage = String.format(Locale.ROOT, "%.1f", summary.averageScore().orElseThrow());
        String unit = summary.ratingCount() == 1 ? "rating" : "ratings";
        return formattedAverage + " (" + summary.ratingCount() + " " + unit + ")";
    }

    private static String tagNamesOrNone(List<Tag> tags) {
        if (tags.isEmpty()) {
            return NONE;
        }
        return tags.stream().map(Tag::name).collect(Collectors.joining(", "));
    }

    private static String joinedOrNone(List<String> values) {
        if (values.isEmpty()) {
            return NONE;
        }
        return String.join(", ", values);
    }

    private static String specifiedOrDefault(String value) {
        if (value == null || value.isBlank()) {
            return NOT_SPECIFIED;
        }
        return value;
    }

    private static String format(LocalDateTime timestamp) {
        return TIMESTAMP.format(timestamp);
    }

    private static void appendLine(StringBuilder output, String line) {
        output.append(line).append(System.lineSeparator());
    }

    private static void appendBlank(StringBuilder output) {
        output.append(System.lineSeparator());
    }
}
