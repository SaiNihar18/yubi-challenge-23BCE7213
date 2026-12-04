package com.bondforge.daycount;

import com.bondforge.domain.DayCountConvention;
import com.bondforge.domain.ReferencePeriod;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * ACT/365 Fixed: actual calendar days divided by 365, also in leap years.
 *
 * <p>Formula: {@code yearFraction = days / 365}. A leap year gives 366/365.
 */
final class Actual365Fixed implements DayCounter {

    @Override
    public DayCountConvention convention() {
        return DayCountConvention.ACT_365_FIXED;
    }

    @Override
    public long days(LocalDate start, LocalDate end) {
        DayCountSupport.requireOrdered(start, end);
        return DayCountSupport.actualDays(start, end);
    }

    @Override
    public BigDecimal yearFraction(LocalDate start, LocalDate end, ReferencePeriod ref) {
        return DayCountSupport.ratio(days(start, end), 365);
    }
}
