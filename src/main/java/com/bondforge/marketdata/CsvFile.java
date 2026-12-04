package com.bondforge.marketdata;

import java.util.List;

/**
 * A CSV file after reading: the rows that were well formed, and an error for each that was not.
 *
 * @param name   file name used in error messages
 * @param rows   well-formed data rows
 * @param errors malformed rows, or one error for the whole file
 */
public record CsvFile(String name, List<CsvRow> rows, List<LoadError> errors) {

    public CsvFile {
        rows = List.copyOf(rows);
        errors = List.copyOf(errors);
    }
}
