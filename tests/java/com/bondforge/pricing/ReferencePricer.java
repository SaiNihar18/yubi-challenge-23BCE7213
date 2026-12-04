package com.bondforge.pricing;

import com.bondforge.domain.BondTerms;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A deliberately simple and slow bond pricer, written only for tests (plan L5.1).
 *
 * <p>It shares no code with the engine: it builds its own coupon dates, counts days one at a time,
 * uses plain double arithmetic and {@code Math.pow}. Only the {@link BondTerms} input is shared.
 * If the engine and this pricer agree on many random bonds, a bug would have to be made twice, in
 * two different ways, to go unnoticed.
 */
final class ReferencePricer {

    private ReferencePricer() {
    }

    /** One coupon period: accrual dates and its reference period. */
    private record Period(LocalDate start, LocalDate end, LocalDate refStart, LocalDate refEnd) {
    }

    static double dirtyPrice(BondTerms bond, LocalDate settlement, double y) {
        List<Period> periods = periods(bond);
        int current = currentIndex(periods, settlement);
        Period now = periods.get(current);
        double w = yearFraction(bond, settlement, now.end(), now) / yearFraction(bond, now.refStart(), now.end(), now);
        int f = couponsPerYear(bond);
        double price = 0;
        for (int i = current; i < periods.size(); i++) {
            Period p = periods.get(i);
            double cashFlow = 100 * bond.couponRate().doubleValue() * yearFraction(bond, p.start(), p.end(), p);
            if (i == periods.size() - 1) {
                cashFlow += 100;
            }
            price += cashFlow / Math.pow(1 + y / f, w + (i - current));
        }
        return price;
    }

    static double accruedInterest(BondTerms bond, LocalDate settlement) {
        List<Period> periods = periods(bond);
        Period now = periods.get(currentIndex(periods, settlement));
        return 100 * bond.couponRate().doubleValue() * yearFraction(bond, now.start(), settlement, now);
    }

    private static int currentIndex(List<Period> periods, LocalDate settlement) {
        for (int i = 0; i < periods.size(); i++) {
            if (periods.get(i).end().isAfter(settlement)) {
                return i;
            }
        }
        throw new IllegalArgumentException("settlement after maturity");
    }

    private static List<Period> periods(BondTerms bond) {
        int months = 12 / couponsPerYear(bond);
        List<LocalDate> dates = new ArrayList<>();
        for (int k = 0; ; k++) {
            LocalDate date = monthsBefore(bond, k * months);
            boolean beforeFirstCoupon = bond.firstCouponDate() != null && date.isBefore(bond.firstCouponDate());
            if (!date.isAfter(bond.issueDate()) || beforeFirstCoupon) {
                break;
            }
            dates.add(date);
        }
        Collections.reverse(dates);
        List<Period> periods = new ArrayList<>();
        LocalDate start = bond.issueDate();
        LocalDate refStart = monthsBefore(bond, dates.size() * months);
        for (LocalDate end : dates) {
            periods.add(new Period(start, end, refStart, end));
            start = end;
            refStart = end;
        }
        return periods;
    }

    private static LocalDate monthsBefore(BondTerms bond, int months) {
        LocalDate maturity = bond.maturityDate();
        LocalDate date = maturity.minusMonths(months);
        boolean maturityIsMonthEnd = maturity.getDayOfMonth() == maturity.lengthOfMonth();
        return bond.endOfMonth() && maturityIsMonthEnd ? date.withDayOfMonth(date.lengthOfMonth()) : date;
    }

    private static int couponsPerYear(BondTerms bond) {
        return switch (bond.frequency()) {
            case ANNUAL -> 1;
            case SEMI_ANNUAL -> 2;
            case QUARTERLY -> 4;
            case MONTHLY -> 12;
        };
    }

    private static double yearFraction(BondTerms bond, LocalDate from, LocalDate to, Period period) {
        return switch (bond.dayCount()) {
            case ACT_360 -> countDays(from, to) / 360.0;
            case ACT_365_FIXED -> countDays(from, to) / 365.0;
            case ACT_ACT_ISDA -> isda(from, to);
            case ACT_ACT_ICMA -> icma(bond, from, to, period);
            case THIRTY_360_BOND_BASIS -> thirty(from, to, false) / 360.0;
            case THIRTY_E_360 -> thirty(from, to, true) / 360.0;
        };
    }

    /** Counts days one by one. */
    private static long countDays(LocalDate from, LocalDate to) {
        long days = 0;
        for (LocalDate d = from; d.isBefore(to); d = d.plusDays(1)) {
            days++;
        }
        return days;
    }

    /** Each day adds 1/366 in a leap year and 1/365 otherwise. */
    private static double isda(LocalDate from, LocalDate to) {
        double sum = 0;
        for (LocalDate d = from; d.isBefore(to); d = d.plusDays(1)) {
            sum += 1.0 / (d.isLeapYear() ? 366 : 365);
        }
        return sum;
    }

    /** Each day adds 1 / (f x length of the notional period that contains it). */
    private static double icma(BondTerms bond, LocalDate from, LocalDate to, Period period) {
        int f = couponsPerYear(bond);
        int months = 12 / f;
        double sum = 0;
        for (LocalDate d = from; d.isBefore(to); d = d.plusDays(1)) {
            LocalDate periodEnd = period.refEnd();
            LocalDate periodStart = period.refStart();
            int back = 1;
            while (d.isBefore(periodStart)) {
                back++;
                periodEnd = periodStart;
                periodStart = shift(period.refEnd(), back * months, bond.endOfMonth());
            }
            sum += 1.0 / (f * countDays(periodStart, periodEnd));
        }
        return sum;
    }

    private static LocalDate shift(LocalDate anchor, int months, boolean endOfMonth) {
        LocalDate date = anchor.minusMonths(months);
        boolean anchorIsMonthEnd = anchor.getDayOfMonth() == anchor.lengthOfMonth();
        return endOfMonth && anchorIsMonthEnd ? date.withDayOfMonth(date.lengthOfMonth()) : date;
    }

    private static double thirty(LocalDate from, LocalDate to, boolean european) {
        int d1 = from.getDayOfMonth();
        int d2 = to.getDayOfMonth();
        if (d1 == 31) {
            d1 = 30;
        }
        if (d2 == 31 && (european || d1 == 30)) {
            d2 = 30;
        }
        return 360.0 * (to.getYear() - from.getYear()) + 30.0 * (to.getMonthValue() - from.getMonthValue()) + (d2 - d1);
    }
}
