package com.bondforge.marketdata;

import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import com.bondforge.numeric.NumberLimits;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Arrays;

/**
 * Turns CSV text into typed values. Every failure is a BondForgeException with INVALID_INPUT_FILE
 * and a message naming the column and the bad value.
 */
final class Fields {

    private Fields() {
    }

    static BigDecimal decimal(String column, String text) {
        BigDecimal value;
        try {
            value = new BigDecimal(text);
        } catch (NumberFormatException e) {
            throw bad(column, text, "is not a number");
        }
        if (!NumberLimits.isWithinRange(value)) {
            throw bad(column, text, "is out of range");
        }
        return value;
    }

    static int integer(String column, String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            throw bad(column, text, "is not a whole number");
        }
    }

    /** A double. Always finite, because {@link #decimal} bounds the size. */
    static double number(String column, String text) {
        return decimal(column, text).doubleValue();
    }

    /** ISO date, for example 2026-12-04. */
    static LocalDate date(String column, String text) {
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            throw bad(column, text, "is not a date in the form yyyy-mm-dd");
        }
    }

    /** {@code true} or {@code false}, any case. Anything else is an error, not false. */
    static boolean bool(String column, String text) {
        if (text.equalsIgnoreCase("true")) {
            return true;
        }
        if (text.equalsIgnoreCase("false")) {
            return false;
        }
        throw bad(column, text, "must be true or false");
    }

    /** An enum constant by name, any case. The message lists the allowed values. */
    static <E extends Enum<E>> E choice(String column, String text, Class<E> type) {
        for (E value : type.getEnumConstants()) {
            if (value.name().equalsIgnoreCase(text)) {
                return value;
            }
        }
        throw bad(column, text, "must be one of " + Arrays.toString(type.getEnumConstants()));
    }

    static BondForgeException invalid(String message) {
        return new BondForgeException(ErrorCode.INVALID_INPUT_FILE, message);
    }

    private static BondForgeException bad(String column, String text, String problem) {
        return invalid("column " + column + ": '" + text + "' " + problem);
    }
}
