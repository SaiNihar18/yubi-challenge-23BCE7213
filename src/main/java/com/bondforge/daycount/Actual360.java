package com.bondforge.daycount;

import com.bondforge.domain.DayCountConvention;
import com.bondforge.domain.ReferencePeriod;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * ACT/360: actual calendar days divided by 360.
 *
 * <p>Formula: {@code yearFraction = days / 360}. A full year gives slightly more than 1
 * (365/360). Common for money market instruments.
 */
final class Actual360 implements DayCounter {

    @Override
    public DayCountConvention convention() {
        return DayCountConvention.ACT_360;
    }

    @Override
    public long days(LocalDate start, LocalDate end) {
        DayCountSupport.requireOrdered(start, end);
        return DayCountSupport.actualDays(start, end);
    }

    @Override
    public BigDecimal yearFraction(LocalDate start, LocalDate end, ReferencePeriod ref) {
        return DayCountSupport.ratio(days(start, end), 360);
    }
}
