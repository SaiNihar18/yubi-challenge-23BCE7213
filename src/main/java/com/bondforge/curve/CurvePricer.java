package com.bondforge.curve;

import com.bondforge.domain.CashFlow;
import com.bondforge.domain.Schedule;
import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import com.bondforge.numeric.ValueAndSlope;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Prices a bond's remaining cash flows off a zero curve, with an optional constant spread.
 *
 * <p>{@code CurveDirty(s) = sum of CF_k x exp(-(z(t_k) + s) x t_k)}, per 100 face, where
 * {@code t_k = ACT/365F(settlement, payment date)} uses the <b>adjusted</b> payment date: this is
 * the real timing of the money, unlike the yield price which works on the coupon cycle.
 *
 * <p>The cash flows are those of the yield price ({@code accrualEnd > settlement}), so the curve
 * price and the accrued interest agree on who gets the next coupon. A cash flow paid on or before
 * settlement (possible with PRECEDING) gets {@code t = 0}, so it is not discounted.
 *
 * <p>Times and zero rates are worked out once, then the price can be evaluated at many spreads
 * (the z-spread solver needs that). The object is immutable and thread safe.
 */
public final class CurvePricer {

    private final double[] times;
    private final double[] amounts;
    private final double[] zeroRates;

    private CurvePricer(double[] times, double[] amounts, double[] zeroRates) {
        this.times = times;
        this.amounts = amounts;
        this.zeroRates = zeroRates;
    }

    public static CurvePricer of(Schedule schedule, LocalDate settlement, YieldCurve curve) {
        List<CashFlow> remaining = schedule.remainingCashFlows(settlement);
        double[] times = new double[remaining.size()];
        double[] amounts = new double[remaining.size()];
        double[] zeroRates = new double[remaining.size()];
        for (int k = 0; k < remaining.size(); k++) {
            CashFlow flow = remaining.get(k);
            long days = ChronoUnit.DAYS.between(settlement, flow.paymentDate());
            times[k] = days > 0 ? days / 365.0 : 0;
            amounts[k] = flow.total().doubleValue();
            zeroRates[k] = curve.zeroRate(times[k]);
        }
        return new CurvePricer(times, amounts, zeroRates);
    }

    /** Dirty price per 100 face at a constant spread over the curve. */
    public double dirtyPrice(double spread) {
        return dirtyPriceAndSlope(spread).value();
    }

    /** Dirty price and its derivative with respect to the spread: {@code - sum of t_k x PV_k}. */
    public ValueAndSlope dirtyPriceAndSlope(double spread) {
        if (!Double.isFinite(spread)) {
            throw new BondForgeException(ErrorCode.YIELD_OUT_OF_RANGE, "spread must be a finite number, got " + spread);
        }
        double price = 0;
        double slope = 0;
        for (int k = 0; k < times.length; k++) {
            double presentValue = amounts[k] * StrictMath.exp(-(zeroRates[k] + spread) * times[k]);
            price += presentValue;
            slope -= times[k] * presentValue;
        }
        if (!Double.isFinite(price) || price <= 0) {
            throw new BondForgeException(ErrorCode.YIELD_OUT_OF_RANGE,
                    "spread " + spread + " gives a price too large or too small to represent");
        }
        return new ValueAndSlope(price, slope);
    }
}
