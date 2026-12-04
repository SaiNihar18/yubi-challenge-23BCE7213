package com.bondforge.numeric;

import java.math.BigDecimal;

/**
 * Size limits for numbers coming from outside (files and the API).
 *
 * <p>A text like {@code 1e999999999} is a legal BigDecimal of a few bytes, but writing it out or
 * adding it to another number needs about a gigabyte. Real prices, rates and amounts never need
 * more than 30 digits on either side of the decimal point.
 */
public final class NumberLimits {

    public static final int MAX_INTEGER_DIGITS = 30;
    public static final int MAX_DECIMAL_PLACES = 30;

    private NumberLimits() {
    }

    /** True if the number has at most 30 digits before and 30 places after the decimal point. */
    public static boolean isWithinRange(BigDecimal value) {
        long integerDigits = (long) value.precision() - value.scale();
        return integerDigits <= MAX_INTEGER_DIGITS && value.scale() <= MAX_DECIMAL_PLACES;
    }
}
