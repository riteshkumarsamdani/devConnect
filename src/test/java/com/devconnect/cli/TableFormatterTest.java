package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class TableFormatterTest {

    @Test
    void padsColumnsSoHeadersAndRowsAlign() {
        List<String> lines = TableFormatter.format(
                List.of("ID", "Title", "Status"),
                List.of(
                        List.of("1", "Deadlock", "UNVERIFIED"),
                        List.of("12", "Timeout", "VERIFIED")));

        assertEquals("ID | Title    | Status", lines.get(0));
        assertEquals("1  | Deadlock | UNVERIFIED", lines.get(1));
        assertEquals("12 | Timeout  | VERIFIED", lines.get(2));
    }

    @Test
    void treatsNullAndEmptyCellsAsBlankAndKeepsColumnAlignment() {
        List<String> lines = TableFormatter.format(
                List.of("Title", "Avg rating", "Status"),
                List.of(
                        Arrays.asList("Alpha", null, "UNVERIFIED"),
                        List.of("Beta", "", "VERIFIED")));

        assertEquals("Title | Avg rating | Status", lines.get(0));
        assertEquals("Alpha |            | UNVERIFIED", lines.get(1));
        assertEquals("Beta  |            | VERIFIED", lines.get(2));
    }

    @Test
    void stripsTrailingSpacesFromEachFormattedLine() {
        List<String> lines = TableFormatter.format(
                List.of("ID", "Name"),
                List.of(List.of("1", "SQL")));

        assertEquals("ID | Name", lines.get(0));
        assertEquals("1  | SQL", lines.get(1));
        assertFalse(lines.get(0).endsWith(" "));
        assertFalse(lines.get(1).endsWith(" "));
    }

    @Test
    void replacesNewlinesInCellsWithASingleSpace() {
        List<String> lines = TableFormatter.format(
                List.of("Title", "Note"),
                List.of(List.of("Line\nbreak", "Win\r\ndows\rnote")));

        assertEquals("Title      | Note", lines.get(0));
        assertEquals("Line break | Win dows note", lines.get(1));
        assertFalse(lines.get(1).contains("\n"));
        assertFalse(lines.get(1).contains("\r"));
    }

    @Test
    void truncateLeavesValuesAtOrBelowTheLimitUnchanged() {
        assertEquals("", TableFormatter.truncate(null, 60));
        assertEquals("Nightly batch deadlock", TableFormatter.truncate("Nightly batch deadlock", 60));
        assertEquals("abcd", TableFormatter.truncate("abcd", 4));
    }

    @Test
    void truncateShortensValuesLongerThanTheLimit() {
        assertEquals("abc...", TableFormatter.truncate("abcdefg", 6));
        assertEquals("1234567...", TableFormatter.truncate("12345678901", 10));
    }

    @Test
    void truncateRejectsMaxLengthBelowTheMarkerWidth() {
        assertThrows(IllegalArgumentException.class, () -> TableFormatter.truncate("abcd", 2));
        assertThrows(IllegalArgumentException.class, () -> TableFormatter.truncate("abcd", 0));
    }

    @Test
    void rejectsMismatchedRowSize() {
        assertThrows(
                IllegalArgumentException.class,
                () -> TableFormatter.format(
                        List.of("ID", "Title"),
                        List.of(List.of("1"))));
    }

    @Test
    void rejectsMissingHeaders() {
        assertThrows(
                IllegalArgumentException.class,
                () -> TableFormatter.format(List.of(), List.of(List.of("1"))));
        assertThrows(
                IllegalArgumentException.class,
                () -> TableFormatter.format(null, List.of()));
    }
}
