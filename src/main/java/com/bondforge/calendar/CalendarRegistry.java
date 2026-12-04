package com.bondforge.calendar;

import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Looks up a holiday calendar by the id a bond refers to.
 *
 * <p>{@code WEEKENDS} is always available. Other ids come from {@code holidays.csv}. An unknown id
 * is an error (NOT_FOUND), never a silent fallback to weekends only: a missing holiday list would
 * move payment and settlement dates without anyone noticing.
 *
 * @param calendars calendars by id
 */
public record CalendarRegistry(Map<String, HolidayCalendar> calendars) {

    public CalendarRegistry {
        calendars = Map.copyOf(calendars);
    }

    /** A registry with {@code WEEKENDS} plus the given holiday calendars. */
    public static CalendarRegistry of(List<HolidayListCalendar> holidayCalendars) {
        Map<String, HolidayCalendar> byId = new HashMap<>();
        byId.put(WeekendCalendar.ID, new WeekendCalendar());
        for (HolidayListCalendar calendar : holidayCalendars) {
            byId.put(calendar.id(), calendar);
        }
        return new CalendarRegistry(byId);
    }

    public HolidayCalendar get(String id) {
        HolidayCalendar calendar = calendars.get(id);
        if (calendar == null) {
            throw new BondForgeException(ErrorCode.NOT_FOUND, "calendar " + id + " not found");
        }
        return calendar;
    }
}
