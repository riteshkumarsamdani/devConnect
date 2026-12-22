package com.devconnect.dto;

/**
 * Unsaved snippet text collected before domain validation.
 */
public record SnippetDraft(String language, String codeText, String explanation) {
}
