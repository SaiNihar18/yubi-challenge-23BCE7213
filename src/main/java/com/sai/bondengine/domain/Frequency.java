package com.sai.bondengine.domain;

import java.time.LocalDate;

/**
 * How many coupons a bond pays per year.
 *
 * <p>A coupon period is {@code 12 / f} months long. The same frequency is used to compound the
 * yield (street convention).
 */
public enum Frequency {
    ANNUAL(1),
    SEMI_ANNUAL(2),
    QUARTERLY(4),
    MONTHLY(12);

    private final int periodsPerYear;

    Frequency(int periodsPerYear) {
        this.periodsPerYear = periodsPerYear;
    }

    /** Number of coupons per year, called {@code f} in the formulas. */
    public int periodsPerYear() {
        return periodsPerYear;
    }

    /** Length of one coupon period in months: {@code 12 / f}. */
    public int monthsPerPeriod() {
        return 12 / periodsPerYear;
    }

    /**
     * The date that is {@code periods} coupon periods before {@code anchor}.
     *
     * <p>The result is always computed in one step from the anchor, never by stepping from the
     * previous result. Stepping would drift: 31 Aug minus 6 months is 28 Feb, and 28 Feb minus
     * 6 months is 28 Aug, not 31 Aug.
     *
     * <p>End-of-month rule: if {@code endOfMonth} is true and the anchor is the last day of its
     * month, the result is moved to the last day of its month too.
     */
    public LocalDate periodsBefore(LocalDate anchor, int periods, boolean endOfMonth) {
        if (periods < 0) {
            throw new IllegalArgumentException("periods must not be negative, got " + periods);
        }
        LocalDate date = anchor.minusMonths((long) periods * monthsPerPeriod());
        if (endOfMonth && isLastDayOfMonth(anchor)) {
            date = date.withDayOfMonth(date.lengthOfMonth());
        }
        return date;
    }

    private static boolean isLastDayOfMonth(LocalDate date) {
        return date.getDayOfMonth() == date.lengthOfMonth();
    }
}
