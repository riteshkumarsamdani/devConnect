package com.devconnect.dto;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Unsaved solution text and optional snippets collected before domain validation.
 */
public record SolutionDraft(String title, String explanation, List<SnippetDraft> snippets) {

    public SolutionDraft {
        snippets = snippets == null
                ? List.of()
                : Collections.unmodifiableList(new ArrayList<>(snippets));
    }
}
