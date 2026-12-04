package com.sai.bondengine.calendar;

import java.time.LocalDate;
import java.util.Set;

/**
 * A calendar with weekends plus a fixed list of holiday dates, for example loaded from
 * {@code holidays.csv}.
 *
 * <p>The holiday set is copied into an immutable set, so changing the caller's set later has no
 * effect and the calendar is safe to share between threads.
 *
 * @param id       calendar identifier that bonds refer to, for example {@code IN-SAMPLE}
 * @param holidays dates that are not business days, in addition to weekends
 */
public record HolidayListCalendar(String id, Set<LocalDate> holidays) implements HolidayCalendar {

    public HolidayListCalendar {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("calendar id must not be blank");
        }
        if (holidays == null) {
            throw new IllegalArgumentException("holidays must not be null");
        }
        holidays = Set.copyOf(holidays);
    }

    @Override
    public boolean isBusinessDay(LocalDate date) {
        return !WeekendCalendar.isWeekend(date) && !holidays.contains(date);
    }
}
