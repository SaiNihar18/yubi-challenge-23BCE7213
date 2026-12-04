package com.bondforge.risk;

import com.bondforge.schedule.TimedCashFlows;

/**
 * Duration, convexity, DV01 and yield elasticity of a bond at a given yield.
 *
 * <p>With {@code PV_k = CF_k / (1 + y/f)^(t_k)} and {@code Dirty = sum of PV_k}:
 * <pre>
 * Macaulay duration (years) = sum (t_k / f) x PV_k / Dirty
 * Modified duration         = Macaulay / (1 + y/f)
 * Convexity                 = sum t_k (t_k + 1) x PV_k / (f^2 x (1 + y/f)^2) / Dirty
 * DV01 (per 100 face)       = Modified x Dirty x 0.0001
 * Yield elasticity          = - Modified x y
 * </pre>
 * Everything is computed in one pass over the cash flows, in schedule order.
 */
public final class RiskCalculator {

    private static final double ONE_BASIS_POINT = 0.0001;

    private RiskCalculator() {
    }

    public static RiskMeasures calculate(TimedCashFlows flows, double y) {
        double base = flows.discountBase(y);
        double f = flows.frequency();
        double dirty = 0;
        double timeWeighted = 0;
        double convexityWeighted = 0;
        for (int k = 0; k < flows.size(); k++) {
            double t = flows.time(k);
            double presentValue = flows.presentValue(k, base);
            dirty += presentValue;
            timeWeighted += t * presentValue;
            convexityWeighted += t * (t + 1) * presentValue;
        }
        TimedCashFlows.requireFinitePrice(dirty, y);
        double macaulay = timeWeighted / f / dirty;
        double modified = macaulay / base;
        double convexity = convexityWeighted / (f * f * base * base) / dirty;
        double dv01 = modified * dirty * ONE_BASIS_POINT;
        double elasticity = -modified * y;
        return new RiskMeasures(dirty, macaulay, modified, convexity, dv01, elasticity);
    }
}
