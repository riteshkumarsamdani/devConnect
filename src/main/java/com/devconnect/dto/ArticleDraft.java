package com.devconnect.dto;

import java.util.List;

/**
 * Unsaved article input collected before domain validation and persistence.
 */
public record ArticleDraft(
        String title,
        Integer categoryId,
        String problemDescription,
        String environment,
        String rootCause,
        String troubleshootingSteps,
        List<String> tags,
        List<SolutionDraft> solutions) {

    public ArticleDraft {
        tags = tags == null ? List.of() : List.copyOf(tags);
        solutions = solutions == null ? List.of() : List.copyOf(solutions);
    }
}
