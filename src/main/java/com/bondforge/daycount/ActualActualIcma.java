package com.bondforge.daycount;

import com.bondforge.domain.DayCountConvention;
import com.bondforge.domain.ReferencePeriod;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * ACT/ACT ICMA: actual days measured against the length of the coupon period.
 *
 * <p>Formula for dates inside one reference period:
 * {@code yearFraction = days(start, end) / (f x days(refStart, refEnd))}.
 * So a full regular period is always exactly {@code 1 / f}, and every regular coupon is exactly
 * {@code face x rate / f}.
 *
 * <p>Long first stub: the part of the range before {@code refStart} is split into earlier notional
 * regular periods, counted backward from {@code refEnd}. Each part is measured against its own
 * notional period, and the parts are added.
 *
 * <p>The range must end on or before {@code refEnd}. A reference period is required.
 */
final class ActualActualIcma implements DayCounter {

    @Override
    public DayCountConvention convention() {
        return DayCountConvention.ACT_ACT_ICMA;
    }

    @Override
    public long days(LocalDate start, LocalDate end) {
        DayCountSupport.requireOrdered(start, end);
        return DayCountSupport.actualDays(start, end);
    }

    @Override
    public BigDecimal yearFraction(LocalDate start, LocalDate end, ReferencePeriod ref) {
        DayCountSupport.requireOrdered(start, end);
        if (ref == null) {
            throw new IllegalArgumentException("ACT/ACT ICMA needs a reference period");
        }
        if (end.isAfter(ref.refEnd())) {
            throw new IllegalArgumentException("end " + end + " is after the reference period end " + ref.refEnd());
        }
        int f = ref.frequency().periodsPerYear();
        BigDecimal total = BigDecimal.ZERO;
        LocalDate periodStart = ref.refStart();
        LocalDate periodEnd = ref.refEnd();
        int periodsBack = 1;
        while (periodEnd.isAfter(start)) {
            total = total.add(fractionInsidePeriod(start, end, periodStart, periodEnd, f));
            periodsBack++;
            periodEnd = periodStart;
            periodStart = ref.frequency().periodsBefore(ref.refEnd(), periodsBack, ref.endOfMonth());
        }
        return total;
    }

    /** The part of [start, end] that lies in [periodStart, periodEnd], as a fraction of a year. */
    private static BigDecimal fractionInsidePeriod(
            LocalDate start, LocalDate end, LocalDate periodStart, LocalDate periodEnd, int f) {
        LocalDate from = start.isAfter(periodStart) ? start : periodStart;
        LocalDate to = end.isBefore(periodEnd) ? end : periodEnd;
        if (!to.isAfter(from)) {
            return BigDecimal.ZERO;
        }
        long periodDays = DayCountSupport.actualDays(periodStart, periodEnd);
        return DayCountSupport.ratio(DayCountSupport.actualDays(from, to), f * periodDays);
    }
}
