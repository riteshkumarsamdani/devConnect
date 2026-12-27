package com.devconnect.dto;

import com.devconnect.exception.ValidationException;

/**
 * Replacement body fields for an existing article. Solutions, tags, and category stay unchanged.
 */
public record ArticleEdit(
        String title,
        String problemDescription,
        String environment,
        String rootCause,
        String troubleshootingSteps) {

    public ArticleEdit {
        title = requireText(title, "Article title is required.");
        problemDescription = requireText(problemDescription, "Problem description is required.");
        environment = optionalText(environment);
        rootCause = optionalText(rootCause);
        troubleshootingSteps = requireText(troubleshootingSteps, "Troubleshooting steps are required.");
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(message);
        }
        return value.trim();
    }

    private static String optionalText(String value) {
        if (value == null) {
            return "";
        }
        return value.trim();
    }
}
