package com.bondforge.curve;

import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Checks market data before it is used, so a broken or old curve can never price a bond silently.
 *
 * <p>Shape rules (INVALID_CURVE):
 * <ul>
 *   <li>a name of 1 to 32 characters and a curve date;</li>
 *   <li>at least 2 points;</li>
 *   <li>tenors greater than 0 and strictly increasing (no duplicates);</li>
 *   <li>every zero rate a finite number from -0.05 to 0.50 (a rate of 7 instead of 0.07 is caught).</li>
 * </ul>
 *
 * <p>Freshness rules (STALE_CURVE), checked against each settlement date:
 * <ul>
 *   <li>the curve date must not be after settlement (that would use future data);</li>
 *   <li>the curve must be at most {@code maxAgeDays} days older than settlement.</li>
 * </ul>
 */
public final class CurveValidator {

    public static final int MIN_POINTS = 2;
    public static final double MIN_RATE = -0.05;
    public static final double MAX_RATE = 0.50;
    public static final int MAX_NAME_LENGTH = 32;

    private CurveValidator() {
    }

    public static void checkShape(String name, LocalDate curveDate, List<CurvePoint> points) {
        check(name != null && !name.isBlank() && name.length() <= MAX_NAME_LENGTH,
                "curve name must be 1 to " + MAX_NAME_LENGTH + " characters, got " + name);
        check(curveDate != null, "curve " + name + ": curve date is required");
        check(points != null && points.size() >= MIN_POINTS,
                "curve " + name + ": needs at least " + MIN_POINTS + " points");
        double previousTenor = 0;
        for (CurvePoint point : points) {
            check(point != null, "curve " + name + ": a point is missing");
            check(Double.isFinite(point.tenorYears()) && point.tenorYears() > previousTenor, "curve " + name
                    + ": tenors must be greater than 0 and strictly increasing, got " + point.tenorYears()
                    + " after " + previousTenor);
            check(Double.isFinite(point.zeroRate()) && point.zeroRate() >= MIN_RATE && point.zeroRate() <= MAX_RATE,
                    "curve " + name + ": zero rate " + point.zeroRate() + " at tenor " + point.tenorYears()
                            + " must be from " + MIN_RATE + " to " + MAX_RATE + " (use a decimal, 0.07 for 7%)");
            previousTenor = point.tenorYears();
        }
    }

    public static void checkFresh(YieldCurve curve, LocalDate settlement, int maxAgeDays) {
        if (curve.curveDate().isAfter(settlement)) {
            throw new BondForgeException(ErrorCode.STALE_CURVE, "curve " + curve.name() + " is dated "
                    + curve.curveDate() + ", after settlement " + settlement);
        }
        long ageDays = ChronoUnit.DAYS.between(curve.curveDate(), settlement);
        if (ageDays > maxAgeDays) {
            throw new BondForgeException(ErrorCode.STALE_CURVE, "curve " + curve.name() + " is dated "
                    + curve.curveDate() + ", " + ageDays + " days before settlement " + settlement
                    + "; the limit is " + maxAgeDays + " days");
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new BondForgeException(ErrorCode.INVALID_CURVE, message);
        }
    }
}
