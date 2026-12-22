package com.devconnect.dto;

import java.util.List;

/**
 * Unsaved solution text and optional snippets collected before domain validation.
 */
public record SolutionDraft(String title, String explanation, List<SnippetDraft> snippets) {

    public SolutionDraft {
        snippets = snippets == null ? List.of() : List.copyOf(snippets);
    }
}
