package com.devconnect.service;

import com.devconnect.domain.Article;
import com.devconnect.domain.CodeSnippet;
import com.devconnect.domain.Solution;
import com.devconnect.domain.Tag;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Builds the labelled plain-text snapshot stored with each article revision.
 * Line breaks are always {@code \n} so stored snapshots stay independent of the host OS.
 */
public final class ArticleSnapshotFormatter {

    private static final String LINE_BREAK = "\n";
    private static final String NOT_SPECIFIED = "Not specified";
    private static final String NO_TAGS = "None";

    private ArticleSnapshotFormatter() {
    }

    public static String format(Article article) {
        Article required = Objects.requireNonNull(article, "article");
        StringBuilder snapshot = new StringBuilder();
        appendLine(snapshot, "Title: " + required.title());
        appendLine(snapshot, "Technology: " + required.category().name());
        appendLine(snapshot, "Tags: " + formattedTags(required.tags()));
        appendBlank(snapshot);
        appendSection(snapshot, "Problem", required.problemDescription());
        appendSection(snapshot, "Environment", specifiedOrDefault(required.environment()));
        appendSection(snapshot, "Root cause", specifiedOrDefault(required.rootCause()));
        appendSection(snapshot, "Troubleshooting steps", required.troubleshootingSteps());
        appendSolutions(snapshot, required.solutions());
        return snapshot.toString().stripTrailing();
    }

    private static String formattedTags(List<Tag> tags) {
        if (tags.isEmpty()) {
            return NO_TAGS;
        }
        List<Tag> sorted = new ArrayList<>(tags);
        sorted.sort(Comparator.comparing(tag -> Tag.normalize(tag.name())));
        List<String> names = new ArrayList<>();
        for (Tag tag : sorted) {
            names.add(tag.name());
        }
        return String.join(", ", names);
    }

    private static void appendSolutions(StringBuilder snapshot, List<Solution> solutions) {
        appendLine(snapshot, "Solutions:");
        for (int index = 0; index < solutions.size(); index++) {
            appendSolution(snapshot, index + 1, solutions.get(index));
        }
    }

    private static void appendSolution(StringBuilder snapshot, int number, Solution solution) {
        appendLine(snapshot, number + ". " + solution.title());
        appendLine(snapshot, solution.explanation());
        for (CodeSnippet snippet : solution.snippets()) {
            appendSnippet(snapshot, snippet);
        }
    }

    private static void appendSnippet(StringBuilder snapshot, CodeSnippet snippet) {
        appendLine(snapshot, "Snippet (" + snippet.language() + "):");
        appendLine(snapshot, snippet.codeText());
        if (!snippet.explanation().isBlank()) {
            appendLine(snapshot, snippet.explanation());
        }
    }

    private static void appendSection(StringBuilder snapshot, String heading, String body) {
        appendLine(snapshot, heading + ":");
        appendLine(snapshot, body);
        appendBlank(snapshot);
    }

    private static String specifiedOrDefault(String value) {
        if (value == null || value.isBlank()) {
            return NOT_SPECIFIED;
        }
        return value;
    }

    private static void appendLine(StringBuilder snapshot, String line) {
        snapshot.append(line).append(LINE_BREAK);
    }

    private static void appendBlank(StringBuilder snapshot) {
        snapshot.append(LINE_BREAK);
    }
}
