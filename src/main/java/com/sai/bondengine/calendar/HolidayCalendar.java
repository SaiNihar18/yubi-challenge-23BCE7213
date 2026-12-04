package com.sai.bondengine.calendar;

import java.time.LocalDate;

/**
 * Answers one question: is this date a business day?
 *
 * <p>Payment dates and settlement dates are moved using a calendar. Implementations must be
 * immutable so one calendar can be shared by many threads.
 */
public interface HolidayCalendar {

    boolean isBusinessDay(LocalDate date);
}
