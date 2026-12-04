package com.bondforge.schedule;

import com.bondforge.calendar.HolidayCalendar;
import com.bondforge.daycount.DayCounter;
import com.bondforge.daycount.DayCounters;
import com.bondforge.domain.BondTerms;
import com.bondforge.domain.CashFlow;
import com.bondforge.domain.Frequency;
import com.bondforge.domain.ReferencePeriod;
import com.bondforge.domain.Schedule;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Builds the cash flow schedule of a bond from its terms.
 *
 * <p>Steps:
 * <ol>
 *   <li>Coupon dates are counted backward from maturity: the k-th date is maturity minus
 *       {@code k x 12/f} months, always computed from maturity itself so dates never drift.</li>
 *   <li>With the end-of-month rule, dates follow month ends when maturity is a month end.</li>
 *   <li>Dates are kept while they are after the issue date, and not before the first coupon date
 *       if one is given.</li>
 *   <li>The first period runs from issue to the first coupon date. If it is not exactly one regular
 *       period, it is a stub (short or long).</li>
 *   <li>Coupon per 100 face = {@code 100 x couponRate x yearFraction(accrualStart, accrualEnd)}.
 *       Principal of 100 is paid with the last coupon.</li>
 *   <li>Only payment dates are moved to business days. Accrual dates stay unadjusted.</li>
 * </ol>
 */
public final class ScheduleGenerator {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private ScheduleGenerator() {
    }

    public static Schedule generate(BondTerms terms, HolidayCalendar calendar) {
        Objects.requireNonNull(terms, "terms");
        Objects.requireNonNull(calendar, "calendar");
        List<LocalDate> couponDates = couponDates(terms);
        DayCounter dayCounter = DayCounters.of(terms.dayCount());

        // The regular period that would end on the first coupon date. Equal to issue means no stub.
        LocalDate notionalFirstStart = terms.frequency()
                .periodsBefore(terms.maturityDate(), couponDates.size(), terms.endOfMonth());

        List<CashFlow> cashFlows = new ArrayList<>(couponDates.size());
        LocalDate accrualStart = terms.issueDate();
        LocalDate referenceStart = notionalFirstStart;
        for (int i = 0; i < couponDates.size(); i++) {
            LocalDate accrualEnd = couponDates.get(i);
            boolean stub = i == 0 && !notionalFirstStart.equals(terms.issueDate());
            boolean last = i == couponDates.size() - 1;
            ReferencePeriod reference =
                    new ReferencePeriod(referenceStart, accrualEnd, terms.frequency(), terms.endOfMonth());
            cashFlows.add(cashFlow(terms, calendar, dayCounter, accrualStart, reference, stub, last));
            accrualStart = accrualEnd;
            referenceStart = accrualEnd;
        }
        return new Schedule(terms, cashFlows);
    }

    /** Coupon dates in increasing order. The last one is the maturity date. */
    static List<LocalDate> couponDates(BondTerms terms) {
        Frequency frequency = terms.frequency();
        LocalDate maturity = terms.maturityDate();
        LocalDate firstCoupon = terms.firstCouponDate();
        List<LocalDate> dates = new ArrayList<>();
        int periodsBack = 0;
        LocalDate date = maturity;
        while (date.isAfter(terms.issueDate()) && (firstCoupon == null || !date.isBefore(firstCoupon))) {
            dates.add(date);
            periodsBack++;
            date = frequency.periodsBefore(maturity, periodsBack, terms.endOfMonth());
        }
        Collections.reverse(dates);
        return dates;
    }

    private static CashFlow cashFlow(BondTerms terms, HolidayCalendar calendar, DayCounter dayCounter,
            LocalDate accrualStart, ReferencePeriod reference, boolean stub, boolean last) {
        LocalDate accrualEnd = reference.refEnd();
        BigDecimal yearFraction = dayCounter.yearFraction(accrualStart, accrualEnd, reference);
        BigDecimal coupon = HUNDRED.multiply(terms.couponRate()).multiply(yearFraction, MathContext.DECIMAL128);
        BigDecimal principal = last ? HUNDRED : BigDecimal.ZERO;
        LocalDate paymentDate = terms.businessDayConvention().adjust(accrualEnd, calendar);
        return new CashFlow(accrualStart, accrualEnd, reference, paymentDate, coupon, principal, stub);
    }
}
