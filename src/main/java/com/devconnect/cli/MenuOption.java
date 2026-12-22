package com.devconnect.cli;

import java.util.Objects;

/**
 * One labelled menu entry and the action it runs.
 */
public record MenuOption(String label, MenuAction action) {

    public MenuOption {
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("Menu option label is required.");
        }
        Objects.requireNonNull(action, "action");
    }
}
