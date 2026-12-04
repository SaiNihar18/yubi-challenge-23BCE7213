package com.bondforge.pricing;

import com.bondforge.domain.BondTerms;
import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import com.bondforge.numeric.BracketedNewtonSolver;
import com.bondforge.numeric.Rounding;
import com.bondforge.numeric.SolverFunction;
import com.bondforge.numeric.SolverResult;
import com.bondforge.numeric.ValueAndSlope;
import com.bondforge.schedule.TimedCashFlows;
import java.math.BigDecimal;

/**
 * Finds the yield that gives a market clean price.
 *
 * <p>It solves {@code Dirty(y) - (cleanPrice + AI) = 0} with the {@link BracketedNewtonSolver}
 * inside the configured yield range (default -0.5 to 2.0).
 *
 * <p>For positive cash flows the price falls strictly as the yield rises, so a root inside the range
 * is unique. If the target price is outside {@code [Dirty(maxYield), Dirty(minYield)]}, no yield in
 * the range can give it, and the request is rejected with YIELD_OUT_OF_RANGE before solving.
 *
 * <p>The search starts at the coupon rate (0.05 for a zero coupon bond), so the same input always
 * follows the same path.
 */
public final class YieldSolver {

    /** The price error must be below this fraction of the target price. */
    public static final double RELATIVE_TOLERANCE = 1e-12;
    /** The estimated yield error must also be below this (DECISIONS D24). */
    public static final double YIELD_TOLERANCE = 1e-12;
    public static final double ZERO_COUPON_START = 0.05;

    private final double minYield;
    private final double maxYield;
    private final BracketedNewtonSolver solver;

    public YieldSolver(double minYield, double maxYield, BracketedNewtonSolver solver) {
        this.minYield = minYield;
        this.maxYield = maxYield;
        this.solver = solver;
    }

    /** Starting point of the search: the coupon rate, or 0.05 for a zero coupon bond. */
    public static double startingYield(BondTerms terms) {
        return terms.isZeroCoupon() ? ZERO_COUPON_START : terms.couponRate().doubleValue();
    }

    public SolverResult solve(TimedCashFlows flows, BigDecimal cleanPrice, BigDecimal accrued, double startYield) {
        checkPrice(cleanPrice);
        if (!flows.dependsOnYield()) {
            throw new BondForgeException(ErrorCode.YIELD_OUT_OF_RANGE, "the price does not depend on the yield: "
                    + "under this bond's day count no time is left before the last payment, so no yield can be solved");
        }
        double target = cleanPrice.add(accrued).doubleValue();
        double highestPrice = flows.dirtyPrice(minYield);
        double lowestPrice = flows.dirtyPrice(maxYield);
        if (target > highestPrice || target < lowestPrice) {
            throw outOfRange(cleanPrice, accrued, lowestPrice, highestPrice);
        }
        SolverFunction priceError = y -> {
            ValueAndSlope price = flows.dirtyPriceAndSlope(y);
            return new ValueAndSlope(price.value() - target, price.slope());
        };
        return solver.solve(priceError, minYield, maxYield, startYield, RELATIVE_TOLERANCE * target, YIELD_TOLERANCE);
    }

    private static void checkPrice(BigDecimal cleanPrice) {
        if (cleanPrice == null) {
            throw new BondForgeException(ErrorCode.INVALID_PRICE, "clean price is required");
        }
        if (cleanPrice.signum() <= 0) {
            throw new BondForgeException(ErrorCode.INVALID_PRICE,
                    "clean price must be greater than 0, got " + cleanPrice.toPlainString());
        }
    }

    private BondForgeException outOfRange(BigDecimal cleanPrice, BigDecimal accrued, double lowestDirty, double highestDirty) {
        BigDecimal lowestClean = Rounding.price(lowestDirty).subtract(Rounding.price(accrued));
        BigDecimal highestClean = Rounding.price(highestDirty).subtract(Rounding.price(accrued));
        return new BondForgeException(ErrorCode.YIELD_OUT_OF_RANGE, "clean price " + cleanPrice.toPlainString()
                + " needs a yield outside [" + minYield + ", " + maxYield + "]; prices in that range go from "
                + lowestClean.toPlainString() + " to " + highestClean.toPlainString());
    }
}
