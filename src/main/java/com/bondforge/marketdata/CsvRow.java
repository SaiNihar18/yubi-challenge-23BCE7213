package com.bondforge.marketdata;

import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import java.util.Map;

/**
 * One data row of a CSV file, with values looked up by column name.
 *
 * @param line   1-based line number in the file, for error messages
 * @param values trimmed values by lower-case column name
 */
public record CsvRow(int line, Map<String, String> values) {

    public CsvRow {
        values = Map.copyOf(values);
    }

    /** The value of a column that must not be empty. */
    public String required(String column) {
        String value = values.get(column);
        if (value == null || value.isEmpty()) {
            throw new BondForgeException(ErrorCode.INVALID_INPUT_FILE, "column " + column + " must not be empty");
        }
        return value;
    }

    /** The value of an optional column, or null when the column is absent or the cell is empty. */
    public String optional(String column) {
        String value = values.get(column);
        return value == null || value.isEmpty() ? null : value;
    }
}
