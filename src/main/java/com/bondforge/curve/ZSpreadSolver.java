package com.bondforge.curve;

import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import com.bondforge.numeric.BracketedNewtonSolver;
import com.bondforge.numeric.SolverFunction;
import com.bondforge.numeric.SolverResult;
import com.bondforge.numeric.ValueAndSlope;

/**
 * Finds the z-spread: the constant spread s over the zero curve with {@code CurveDirty(s) = market
 * dirty price}.
 *
 * <p>It says how much extra yield, over the whole curve, the market demands for this bond (credit
 * and liquidity risk). Searched in {@code [-0.05, 1.0]} (-500 to 10,000 basis points), starting
 * at 0, with the same {@link BracketedNewtonSolver} as the yield.
 */
public final class ZSpreadSolver {

    public static final double MIN_SPREAD = -0.05;
    public static final double MAX_SPREAD = 1.0;
    public static final double RELATIVE_TOLERANCE = 1e-12;
    public static final double SPREAD_TOLERANCE = 1e-12;

    private final BracketedNewtonSolver solver;

    public ZSpreadSolver(BracketedNewtonSolver solver) {
        this.solver = solver;
    }

    public SolverResult solve(CurvePricer pricer, double marketDirtyPrice) {
        double highestPrice = pricer.dirtyPrice(MIN_SPREAD);
        double lowestPrice = pricer.dirtyPrice(MAX_SPREAD);
        if (!(marketDirtyPrice <= highestPrice && marketDirtyPrice >= lowestPrice)) {
            throw new BondForgeException(ErrorCode.YIELD_OUT_OF_RANGE, "dirty price " + marketDirtyPrice
                    + " needs a z-spread outside [-500, 10000] bps; curve prices in that range go from "
                    + lowestPrice + " to " + highestPrice);
        }
        SolverFunction priceError = s -> {
            ValueAndSlope price = pricer.dirtyPriceAndSlope(s);
            return new ValueAndSlope(price.value() - marketDirtyPrice, price.slope());
        };
        return solver.solve(priceError, MIN_SPREAD, MAX_SPREAD, 0,
                RELATIVE_TOLERANCE * marketDirtyPrice, SPREAD_TOLERANCE);
    }
}
