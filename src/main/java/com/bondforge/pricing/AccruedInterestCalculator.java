package com.bondforge.pricing;

import com.bondforge.daycount.DayCounters;
import com.bondforge.domain.BondTerms;
import com.bondforge.domain.CashFlow;
import com.bondforge.domain.Schedule;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;

/**
 * Accrued interest: the part of the current coupon earned by the seller up to settlement.
 *
 * <p>Formula, per 100 face:
 * {@code AI = 100 x couponRate x yearFraction(accrualStart, settlement)}, using the bond's day count
 * and the reference period of the current coupon period.
 *
 * <p>On a coupon date the AI is 0: that coupon belongs to the seller, and the buyer's period starts
 * on that date.
 *
 * <p>Example: 6% semi-annual 30/360, last coupon 15 Jan 2026, settlement 10 Mar 2026:
 * 55 days, so {@code AI = 100 x 0.06 x 55 / 360 = 0.916667}.
 */
public final class AccruedInterestCalculator {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private AccruedInterestCalculator() {
    }

    /** Accrued interest per 100 face, at full precision (not rounded). */
    public static BigDecimal accruedPer100(Schedule schedule, LocalDate settlement) {
        CashFlow current = schedule.currentPeriod(settlement);
        BondTerms terms = schedule.terms();
        BigDecimal yearFraction = DayCounters.of(terms.dayCount())
                .yearFraction(current.accrualStart(), settlement, current.reference());
        return HUNDRED.multiply(terms.couponRate()).multiply(yearFraction, MathContext.DECIMAL128);
    }
}
