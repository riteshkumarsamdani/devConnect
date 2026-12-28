package com.devconnect.cli;

import java.util.ArrayList;
import java.util.List;

/**
 * Formats console tables with aligned columns and truncated cell text.
 */
public final class TableFormatter {

    static final int MAX_TEXT_WIDTH = 60;
    private static final String COLUMN_SEPARATOR = " | ";
    private static final String TRUNCATION_MARKER = "...";

    private TableFormatter() {
    }

    public static List<String> format(List<String> headers, List<List<String>> rows) {
        validate(headers, rows);
        List<String> normalizedHeaders = normalizeRow(headers);
        List<List<String>> normalizedRows = new ArrayList<>();
        for (List<String> row : rows) {
            normalizedRows.add(normalizeRow(row));
        }
        int[] widths = columnWidths(normalizedHeaders, normalizedRows);
        List<String> lines = new ArrayList<>();
        lines.add(formatLine(normalizedHeaders, widths));
        for (List<String> row : normalizedRows) {
            lines.add(formatLine(row, widths));
        }
        return List.copyOf(lines);
    }

    public static String truncate(String value, int maxLength) {
        if (maxLength < TRUNCATION_MARKER.length()) {
            throw new IllegalArgumentException("maxLength must be at least " + TRUNCATION_MARKER.length() + ".");
        }
        String text = value == null ? "" : value;
        if (text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, maxLength - TRUNCATION_MARKER.length()) + TRUNCATION_MARKER;
    }

    private static void validate(List<String> headers, List<List<String>> rows) {
        if (headers == null || headers.isEmpty()) {
            throw new IllegalArgumentException("Table headers are required.");
        }
        if (rows == null) {
            throw new IllegalArgumentException("Table rows are required.");
        }
        for (List<String> row : rows) {
            if (row == null || row.size() != headers.size()) {
                throw new IllegalArgumentException("Each table row must match the header column count.");
            }
        }
    }

    private static List<String> normalizeRow(List<String> cells) {
        List<String> normalized = new ArrayList<>(cells.size());
        for (String cell : cells) {
            normalized.add(normalizeCell(cell));
        }
        return normalized;
    }

    private static String normalizeCell(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\r\n", " ").replace('\r', ' ').replace('\n', ' ');
    }

    private static int[] columnWidths(List<String> headers, List<List<String>> rows) {
        int[] widths = new int[headers.size()];
        for (int column = 0; column < headers.size(); column++) {
            widths[column] = headers.get(column).length();
        }
        for (List<String> row : rows) {
            for (int column = 0; column < row.size(); column++) {
                widths[column] = Math.max(widths[column], row.get(column).length());
            }
        }
        return widths;
    }

    private static String formatLine(List<String> cells, int[] widths) {
        StringBuilder line = new StringBuilder();
        for (int column = 0; column < cells.size(); column++) {
            if (column > 0) {
                line.append(COLUMN_SEPARATOR);
            }
            line.append(padRight(cells.get(column), widths[column]));
        }
        return stripTrailingSpaces(line.toString());
    }

    private static String padRight(String value, int width) {
        if (value.length() >= width) {
            return value;
        }
        return value + " ".repeat(width - value.length());
    }

    private static String stripTrailingSpaces(String line) {
        int end = line.length();
        while (end > 0 && line.charAt(end - 1) == ' ') {
            end--;
        }
        return line.substring(0, end);
    }
}
