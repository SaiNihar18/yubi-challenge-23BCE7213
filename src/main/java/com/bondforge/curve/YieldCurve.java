package com.bondforge.curve;

import java.time.LocalDate;
import java.util.List;

/**
 * A zero curve: continuously compounded zero rates by tenor, observed on one date.
 *
 * <p>Between two points the rate is interpolated linearly. Before the first point and after the
 * last point it stays flat at the nearest point's rate.
 *
 * <p>Discount factor at time t (years) with a spread s: {@code DF(t) = exp(-(z(t) + s) x t)}.
 *
 * <p>The constructor runs {@link CurveValidator#checkShape}, so an invalid curve cannot exist.
 *
 * @param name      curve name, for example {@code INR-ZERO-SAMPLE}
 * @param curveDate date the rates were observed
 * @param points    the points, in increasing tenor order
 */
public record YieldCurve(String name, LocalDate curveDate, List<CurvePoint> points) {

    public YieldCurve {
        CurveValidator.checkShape(name, curveDate, points);
        points = List.copyOf(points);
    }

    /** Zero rate at {@code t} years: linear between points, flat outside them. */
    public double zeroRate(double t) {
        CurvePoint first = points.get(0);
        if (t <= first.tenorYears()) {
            return first.zeroRate();
        }
        for (int i = 1; i < points.size(); i++) {
            CurvePoint right = points.get(i);
            if (t <= right.tenorYears()) {
                CurvePoint left = points.get(i - 1);
                double weight = (t - left.tenorYears()) / (right.tenorYears() - left.tenorYears());
                return left.zeroRate() + weight * (right.zeroRate() - left.zeroRate());
            }
        }
        return points.get(points.size() - 1).zeroRate();
    }

    /** {@code exp(-(z(t) + spread) x t)}, with StrictMath. */
    public double discountFactor(double t, double spread) {
        return StrictMath.exp(-(zeroRate(t) + spread) * t);
    }
}
