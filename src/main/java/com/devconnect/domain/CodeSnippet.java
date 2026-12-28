package com.devconnect.domain;

import com.devconnect.exception.ValidationException;

/**
 * Code attached to a solution. Language and code text are required; explanation is optional.
 */
public final class CodeSnippet {

    private final int id;
    private final String language;
    private final String codeText;
    private final String explanation;

    public CodeSnippet(int id, String language, String codeText, String explanation) {
        this.id = requireNonNegativeId(id);
        this.language = requireText(language, "Code snippet language is required.");
        this.codeText = requireCodeText(codeText);
        this.explanation = optionalText(explanation);
    }

    public int id() {
        return id;
    }

    public String language() {
        return language;
    }

    public String codeText() {
        return codeText;
    }

    public String explanation() {
        return explanation;
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(message);
        }
        return value.trim();
    }

    private static String requireCodeText(String value) {
        if (value == null || value.isBlank()) {
            throw new ValidationException("Code snippet code is required.");
        }
        return value;
    }

    private static String optionalText(String value) {
        if (value == null) {
            return "";
        }
        return value.trim();
    }

    private static int requireNonNegativeId(int id) {
        if (id < 0) {
            throw new ValidationException("Code snippet id cannot be negative.");
        }
        return id;
    }
}
