package com.sai.bondengine.calendar;

import java.time.DayOfWeek;
import java.time.LocalDate;

/**
 * A calendar where only Saturday and Sunday are holidays.
 *
 * <p>It is the default when a bond has no holiday list. It has no state, so one instance can be
 * shared freely.
 */
public final class WeekendCalendar implements HolidayCalendar {

    /** Calendar id used by bonds that only skip weekends. */
    public static final String ID = "WEEKENDS";

    @Override
    public boolean isBusinessDay(LocalDate date) {
        return !isWeekend(date);
    }

    /** True for Saturday and Sunday. */
    public static boolean isWeekend(LocalDate date) {
        DayOfWeek day = date.getDayOfWeek();
        return day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY;
    }
}
