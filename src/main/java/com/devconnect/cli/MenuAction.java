package com.devconnect.cli;

/**
 * Action invoked when a menu option is selected.
 */
@FunctionalInterface
public interface MenuAction {

    /**
     * Runs the selected option.
     *
     * @return {@code true} to keep showing the menu, or {@code false} to leave it
     */
    boolean execute();
}
