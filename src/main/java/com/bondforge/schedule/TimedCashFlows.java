package com.bondforge.schedule;

import com.bondforge.daycount.DayCounter;
import com.bondforge.daycount.DayCounters;
import com.bondforge.domain.CashFlow;
import com.bondforge.domain.ReferencePeriod;
import com.bondforge.domain.Schedule;
import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import com.bondforge.numeric.ValueAndSlope;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.List;

/**
 * The cash flows still to be paid after settlement, each with its time measured in coupon periods.
 * This is the input to the street-convention price formula.
 *
 * <p>Times: {@code t_k = w + k} for k = 0, 1, ..., n-1, where
 * {@code w = yearFraction(settlement, next coupon) / yearFraction(period start, next coupon)} is the
 * fraction of the current period still to run (bond's own day count). On a coupon date {@code w = 1}.
 * In a long first stub {@code w} can be more than 1.
 *
 * <p>Price: {@code Dirty(y) = sum of CF_k / (1 + y/f)^(t_k)}, per 100 face, summed in schedule order.
 *
 * <p>It is built once per settlement date and then evaluated at many yields by the solver. It is
 * immutable (the arrays are private and never changed), so it is thread safe.
 */
public final class TimedCashFlows {

    private final double[] times;
    private final double[] amounts;
    private final int frequency;

    private TimedCashFlows(double[] times, double[] amounts, int frequency) {
        this.times = times;
        this.amounts = amounts;
        this.frequency = frequency;
    }

    /** Builds the timed cash flows paid after {@code settlement}. */
    public static TimedCashFlows of(Schedule schedule, LocalDate settlement) {
        List<CashFlow> remaining = schedule.remainingCashFlows(settlement);
        DayCounter dayCounter = DayCounters.of(schedule.terms().dayCount());
        double w = fractionOfPeriodLeft(dayCounter, settlement, remaining.get(0).reference());
        double[] times = new double[remaining.size()];
        double[] amounts = new double[remaining.size()];
        for (int k = 0; k < remaining.size(); k++) {
            times[k] = w + k;
            amounts[k] = remaining.get(k).total().doubleValue();
        }
        return new TimedCashFlows(times, amounts, schedule.terms().frequency().periodsPerYear());
    }

    /**
     * {@code w}: the reference period start is the previous coupon date for a regular period, and
     * the notional start for a stub (DECISIONS D14).
     */
    static double fractionOfPeriodLeft(DayCounter dayCounter, LocalDate settlement, ReferencePeriod reference) {
        BigDecimal toNextCoupon = dayCounter.yearFraction(settlement, reference.refEnd(), reference);
        BigDecimal wholePeriod = dayCounter.yearFraction(reference.refStart(), reference.refEnd(), reference);
        return toNextCoupon.divide(wholePeriod, MathContext.DECIMAL128).doubleValue();
    }

    /** Dirty price per 100 face at yield {@code y}. */
    public double dirtyPrice(double y) {
        double base = discountBase(y);
        double price = 0;
        for (int k = 0; k < times.length; k++) {
            price += presentValue(k, base);
        }
        return requireFinitePrice(price, y);
    }

    /**
     * Dirty price and its derivative with respect to yield:
     * {@code dDirty/dy = - sum of t_k x CF_k / (f x (1 + y/f)^(t_k + 1))}.
     */
    public ValueAndSlope dirtyPriceAndSlope(double y) {
        double base = discountBase(y);
        double price = 0;
        double slope = 0;
        for (int k = 0; k < times.length; k++) {
            double presentValue = presentValue(k, base);
            price += presentValue;
            slope -= times[k] * presentValue / (frequency * base);
        }
        return new ValueAndSlope(requireFinitePrice(price, y), slope);
    }

    /**
     * {@code 1 + y/f}. Rejects a yield that is not a finite number or that is at or below
     * {@code -f}, where the base would not be positive.
     */
    public double discountBase(double y) {
        if (!Double.isFinite(y) || y <= -frequency) {
            throw new BondForgeException(ErrorCode.YIELD_OUT_OF_RANGE,
                    "yield " + y + " must be a finite number greater than " + (-frequency));
        }
        return 1 + y / frequency;
    }

    /** {@code CF_k / base^(t_k)}, with StrictMath so every JVM gives the same bits. */
    public double presentValue(int k, double base) {
        return amounts[k] / StrictMath.pow(base, times[k]);
    }

    /**
     * False when every remaining cash flow has time 0, so the price is the same at every yield.
     * This happens under 30/360 when settlement is on the 30th and the last payment on the 31st:
     * day 31 counts as day 30, so no time is left. A yield then cannot be solved from a price.
     */
    public boolean dependsOnYield() {
        return times[times.length - 1] > 0;
    }

    public int size() {
        return times.length;
    }

    public double time(int k) {
        return times[k];
    }

    public double amount(int k) {
        return amounts[k];
    }

    public int frequency() {
        return frequency;
    }

    /**
     * Refuses a price that overflowed to infinity or underflowed to 0, with YIELD_OUT_OF_RANGE.
     * Every caller that sums present values must use it, so a raw infinity never reaches output.
     */
    public static double requireFinitePrice(double price, double y) {
        if (!Double.isFinite(price) || price <= 0) {
            throw new BondForgeException(ErrorCode.YIELD_OUT_OF_RANGE,
                    "yield " + y + " gives a price too large or too small to represent");
        }
        return price;
    }
}
