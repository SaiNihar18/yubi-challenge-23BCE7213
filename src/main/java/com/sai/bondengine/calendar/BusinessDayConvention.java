package com.sai.bondengine.calendar;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Objects;

/**
 * How a date that falls on a holiday is moved to a business day.
 *
 * <ul>
 *   <li>UNADJUSTED: keep the date.</li>
 *   <li>FOLLOWING: move forward to the next business day.</li>
 *   <li>PRECEDING: move back to the previous business day.</li>
 *   <li>MODIFIED_FOLLOWING: move forward, unless that changes the month; then move back.</li>
 * </ul>
 *
 * <p>Example: 31 Jan 2026 is a Saturday. FOLLOWING gives Monday 2 Feb, MODIFIED_FOLLOWING gives
 * Friday 30 Jan.
 */
public enum BusinessDayConvention {
    UNADJUSTED,
    FOLLOWING,
    MODIFIED_FOLLOWING,
    PRECEDING;

    /** Search limit. A real calendar never has a year without a business day. */
    static final int MAX_SEARCH_DAYS = 366;

    static final int FORWARD = 1;
    static final int BACKWARD = -1;

    /** Returns the date moved by this convention. A business day is always returned unchanged. */
    public LocalDate adjust(LocalDate date, HolidayCalendar calendar) {
        Objects.requireNonNull(date, "date");
        Objects.requireNonNull(calendar, "calendar");
        return switch (this) {
            case UNADJUSTED -> date;
            case FOLLOWING -> roll(date, calendar, FORWARD);
            case PRECEDING -> roll(date, calendar, BACKWARD);
            case MODIFIED_FOLLOWING -> modifiedFollowing(date, calendar);
        };
    }

    private static LocalDate modifiedFollowing(LocalDate date, HolidayCalendar calendar) {
        LocalDate following = roll(date, calendar, FORWARD);
        if (YearMonth.from(following).equals(YearMonth.from(date))) {
            return following;
        }
        return roll(date, calendar, BACKWARD);
    }

    /**
     * Steps one day at a time in {@code direction} (+1 or -1) until a business day is found.
     * Returns {@code date} itself if it is already a business day.
     */
    static LocalDate roll(LocalDate date, HolidayCalendar calendar, int direction) {
        LocalDate candidate = date;
        for (int step = 0; step <= MAX_SEARCH_DAYS; step++) {
            if (calendar.isBusinessDay(candidate)) {
                return candidate;
            }
            candidate = candidate.plusDays(direction);
        }
        throw new IllegalStateException(
                "No business day within " + MAX_SEARCH_DAYS + " days of " + date + ". Check the holiday calendar.");
    }
}
