package com.bondforge.daycount;

import com.bondforge.domain.DayCountConvention;
import com.bondforge.domain.ReferencePeriod;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * ACT/ACT ISDA: actual days, split by calendar year.
 *
 * <p>Formula: {@code yearFraction = (days in non-leap years) / 365 + (days in leap years) / 366}.
 *
 * <p>Example: 1 Nov 2027 to 1 Mar 2028 has 61 days in 2027 and 60 days in 2028 (a leap year), so
 * the fraction is 61/365 + 60/366 = 0.331058.
 */
final class ActualActualIsda implements DayCounter {

    @Override
    public DayCountConvention convention() {
        return DayCountConvention.ACT_ACT_ISDA;
    }

    @Override
    public long days(LocalDate start, LocalDate end) {
        DayCountSupport.requireOrdered(start, end);
        return DayCountSupport.actualDays(start, end);
    }

    @Override
    public BigDecimal yearFraction(LocalDate start, LocalDate end, ReferencePeriod ref) {
        DayCountSupport.requireOrdered(start, end);
        long leapYearDays = 0;
        long otherDays = 0;
        LocalDate cursor = start;
        while (cursor.isBefore(end)) {
            LocalDate nextNewYear = LocalDate.of(cursor.getYear() + 1, 1, 1);
            LocalDate segmentEnd = nextNewYear.isBefore(end) ? nextNewYear : end;
            long segmentDays = DayCountSupport.actualDays(cursor, segmentEnd);
            if (cursor.isLeapYear()) {
                leapYearDays += segmentDays;
            } else {
                otherDays += segmentDays;
            }
            cursor = segmentEnd;
        }
        return DayCountSupport.ratio(otherDays, 365).add(DayCountSupport.ratio(leapYearDays, 366));
    }
}
