package com.bondforge.marketdata;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A small, strict CSV reader for our input files. No library: our files never need quoting.
 *
 * <p>Rules:
 * <ul>
 *   <li>The first line is the header. Columns are found by name (case does not matter), so column
 *       order does not matter. Extra columns are ignored.</li>
 *   <li>Every value is trimmed. An empty value is allowed; the loader decides if it is required.</li>
 *   <li>A row with a double quote is rejected: quoting is not supported, and guessing could read a
 *       number wrongly.</li>
 *   <li>A row with the wrong number of cells is rejected. Blank lines are skipped.</li>
 *   <li>A missing file, an empty file, a duplicate header or a missing required column fails the
 *       whole file, reported as one error. A bad row fails only that row.</li>
 * </ul>
 */
public final class CsvReader {

    private static final char BYTE_ORDER_MARK = '﻿';

    private CsvReader() {
    }

    public static CsvFile read(Path path, Set<String> requiredColumns) {
        String name = path.getFileName().toString();
        List<String> lines;
        try {
            lines = Files.readAllLines(path, StandardCharsets.UTF_8);
        } catch (NoSuchFileException e) {
            return fileError(name, 0, "file not found: " + path);
        } catch (IOException e) {
            return fileError(name, 0, "cannot read file: " + e.getMessage());
        }
        if (lines.isEmpty() || lines.get(0).isBlank()) {
            return fileError(name, 1, "the first line must be a header");
        }
        List<String> header = parseHeader(lines.get(0));
        String headerProblem = checkHeader(header, requiredColumns);
        if (headerProblem != null) {
            return fileError(name, 1, headerProblem);
        }
        List<CsvRow> rows = new ArrayList<>();
        List<LoadError> errors = new ArrayList<>();
        for (int i = 1; i < lines.size(); i++) {
            readRow(name, i + 1, lines.get(i), header, rows, errors);
        }
        return new CsvFile(name, rows, errors);
    }

    private static void readRow(String file, int lineNumber, String line, List<String> header,
            List<CsvRow> rows, List<LoadError> errors) {
        if (line.isBlank()) {
            return;
        }
        if (line.indexOf('"') >= 0) {
            errors.add(new LoadError(file, lineNumber, "quoted fields are not supported"));
            return;
        }
        String[] cells = line.split(",", -1);
        if (cells.length != header.size()) {
            errors.add(new LoadError(file, lineNumber,
                    "expected " + header.size() + " columns, found " + cells.length));
            return;
        }
        Map<String, String> values = new HashMap<>();
        for (int c = 0; c < cells.length; c++) {
            values.put(header.get(c), cells[c].trim());
        }
        rows.add(new CsvRow(lineNumber, values));
    }

    private static List<String> parseHeader(String line) {
        String clean = line.charAt(0) == BYTE_ORDER_MARK ? line.substring(1) : line;
        List<String> header = new ArrayList<>();
        for (String cell : clean.split(",", -1)) {
            header.add(cell.trim().toLowerCase());
        }
        return header;
    }

    /** Returns a description of the header problem, or null if the header is fine. */
    private static String checkHeader(List<String> header, Set<String> requiredColumns) {
        Set<String> seen = new HashSet<>();
        for (String column : header) {
            if (!seen.add(column)) {
                return "duplicate column " + column;
            }
        }
        for (String required : requiredColumns) {
            if (!seen.contains(required)) {
                return "missing required column " + required;
            }
        }
        return null;
    }

    private static CsvFile fileError(String name, int line, String message) {
        return new CsvFile(name, List.of(), List.of(new LoadError(name, line, message)));
    }
}
