package com.bondforge.numeric;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * The one place where results are rounded for output, always with HALF_EVEN (banker's rounding).
 *
 * <p>Rounding happens only at the output boundary. All calculations keep full precision.
 *
 * <table>
 *   <caption>Output scales</caption>
 *   <tr><td>prices and accrued interest</td><td>6 decimals</td></tr>
 *   <tr><td>yield (decimal form)</td><td>8 decimals</td></tr>
 *   <tr><td>durations, convexity, elasticity</td><td>6 decimals</td></tr>
 *   <tr><td>DV01</td><td>8 decimals</td></tr>
 *   <tr><td>z-spread in basis points</td><td>4 decimals</td></tr>
 *   <tr><td>demand quantity</td><td>6 decimals</td></tr>
 * </table>
 *
 * <p>A double is converted with {@code new BigDecimal(double)}, which keeps its exact binary value,
 * so the rounding result does not depend on how the double would be printed.
 */
public final class Rounding {

    public static final int PRICE_SCALE = 6;
    public static final int YIELD_SCALE = 8;
    public static final int RISK_SCALE = 6;
    public static final int DV01_SCALE = 8;
    public static final int SPREAD_BPS_SCALE = 4;
    public static final int QUANTITY_SCALE = 6;

    private Rounding() {
    }

    public static BigDecimal quantity(double value) {
        return toScale(value, QUANTITY_SCALE);
    }

    public static BigDecimal price(BigDecimal value) {
        return value.setScale(PRICE_SCALE, RoundingMode.HALF_EVEN);
    }

    public static BigDecimal price(double value) {
        return toScale(value, PRICE_SCALE);
    }

    public static BigDecimal yield(double value) {
        return toScale(value, YIELD_SCALE);
    }

    public static BigDecimal risk(double value) {
        return toScale(value, RISK_SCALE);
    }

    public static BigDecimal dv01(double value) {
        return toScale(value, DV01_SCALE);
    }

    public static BigDecimal spreadBps(double value) {
        return toScale(value, SPREAD_BPS_SCALE);
    }

    /** Rounds a double. NaN or infinity is a bug upstream, so it is refused, never printed. */
    static BigDecimal toScale(double value, int scale) {
        if (!Double.isFinite(value)) {
            throw new IllegalStateException("Result is not a finite number: " + value);
        }
        return new BigDecimal(value).setScale(scale, RoundingMode.HALF_EVEN);
    }
}
