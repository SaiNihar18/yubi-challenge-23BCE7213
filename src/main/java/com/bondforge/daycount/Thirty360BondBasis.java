package com.bondforge.daycount;

import com.bondforge.domain.DayCountConvention;
import com.bondforge.domain.ReferencePeriod;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 30/360 Bond Basis (US): every month counts as 30 days.
 *
 * <p>Day rules, applied in order:
 * <ol>
 *   <li>If D1 is 31, set D1 to 30.</li>
 *   <li>If D2 is 31 and D1 is now 30 (it was 30 or 31), set D2 to 30.</li>
 * </ol>
 * Then {@code days = 360(Y2-Y1) + 30(M2-M1) + (D2-D1)} and {@code yearFraction = days / 360}.
 *
 * <p>Example: 15 Jan to 31 Mar 2026 is 76 days, because D1 is 15, so D2 stays 31.
 * The special February month-end rule of some variants is not applied.
 */
final class Thirty360BondBasis implements DayCounter {

    @Override
    public DayCountConvention convention() {
        return DayCountConvention.THIRTY_360_BOND_BASIS;
    }

    @Override
    public long days(LocalDate start, LocalDate end) {
        DayCountSupport.requireOrdered(start, end);
        int d1 = start.getDayOfMonth();
        int d2 = end.getDayOfMonth();
        if (d1 == 31) {
            d1 = 30;
        }
        if (d2 == 31 && d1 == 30) {
            d2 = 30;
        }
        return DayCountSupport.thirty360Days(start, d1, end, d2);
    }

    @Override
    public BigDecimal yearFraction(LocalDate start, LocalDate end, ReferencePeriod ref) {
        return DayCountSupport.ratio(days(start, end), 360);
    }
}
