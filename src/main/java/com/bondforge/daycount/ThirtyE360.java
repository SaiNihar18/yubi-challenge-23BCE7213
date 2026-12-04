package com.bondforge.daycount;

import com.bondforge.domain.DayCountConvention;
import com.bondforge.domain.ReferencePeriod;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 30E/360 (Eurobond basis): every month counts as 30 days, and day 31 always becomes 30.
 *
 * <p>Day rules: if D1 is 31, set D1 to 30. If D2 is 31, set D2 to 30.
 * Then {@code days = 360(Y2-Y1) + 30(M2-M1) + (D2-D1)} and {@code yearFraction = days / 360}.
 *
 * <p>Example: 15 Jan to 31 Mar 2026 is 75 days here, but 76 days under Bond Basis.
 */
final class ThirtyE360 implements DayCounter {

    @Override
    public DayCountConvention convention() {
        return DayCountConvention.THIRTY_E_360;
    }

    @Override
    public long days(LocalDate start, LocalDate end) {
        DayCountSupport.requireOrdered(start, end);
        int d1 = start.getDayOfMonth();
        int d2 = end.getDayOfMonth();
        if (d1 == 31) {
            d1 = 30;
        }
        if (d2 == 31) {
            d2 = 30;
        }
        return DayCountSupport.thirty360Days(start, d1, end, d2);
    }

    @Override
    public BigDecimal yearFraction(LocalDate start, LocalDate end, ReferencePeriod ref) {
        return DayCountSupport.ratio(days(start, end), 360);
    }
}
