package com.sai.bondengine.calendar;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Finds the settlement date of a trade: the trade date plus a number of business days.
 *
 * <p>Indian bonds settle T+1, so the default lag is 1. Example: a trade on Friday 4 Dec 2026
 * settles on Monday 7 Dec 2026.
 *
 * <p>With a lag of 0, a trade on a non-business day settles on the next business day.
 */
public final class SettlementCalculator {

    private SettlementCalculator() {
    }

    /**
     * Moves forward {@code businessDays} business days from {@code date}. Each step counts the next
     * business day after the previous result. A lag of 0 returns {@code date}, or the next business
     * day if {@code date} is not one.
     */
    public static LocalDate addBusinessDays(LocalDate date, int businessDays, HolidayCalendar calendar) {
        Objects.requireNonNull(date, "date");
        Objects.requireNonNull(calendar, "calendar");
        if (businessDays < 0) {
            throw new IllegalArgumentException("businessDays must not be negative, got " + businessDays);
        }
        if (businessDays == 0) {
            return BusinessDayConvention.roll(date, calendar, BusinessDayConvention.FORWARD);
        }
        LocalDate result = date;
        for (int i = 0; i < businessDays; i++) {
            result = BusinessDayConvention.roll(result.plusDays(1), calendar, BusinessDayConvention.FORWARD);
        }
        return result;
    }
}
