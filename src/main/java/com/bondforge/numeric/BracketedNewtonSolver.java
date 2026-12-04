package com.bondforge.numeric;

import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;

/**
 * Finds x where f(x) = 0 inside a bracket [lower, upper], using Newton's method made safe by
 * bisection. Used for both the yield and the z-spread.
 *
 * <p>Newton's method is fast near the root (the error roughly squares each step) but can jump far
 * away on a curved function. Bisection is slow but cannot fail once the root is bracketed. This
 * solver takes a Newton step when it is safe and a bisection step otherwise:
 * <ol>
 *   <li>Each step first shrinks the bracket: the current point replaces the bracket end whose
 *       value has the same sign.</li>
 *   <li>Newton step: {@code next = x - f(x) / f'(x)}.</li>
 *   <li>The Newton step is used only if it stays inside the bracket and makes |f| smaller.
 *       Otherwise the solver bisects: {@code next = (lower + upper) / 2}.</li>
 *   <li>Stop when both {@code |f(x)| < valueTolerance} and the estimated distance to the root
 *       {@code |f(x) / f'(x)| < xTolerance}, or when the bracket is narrower than 1e-14.</li>
 * </ol>
 *
 * <p>Why two tolerances: a small |f| alone does not mean x is close to the root when the function
 * is flat. For a bond two days from maturity the price hardly moves with yield, so a price error
 * of 1e-10 can hide a yield error of 2e-10.
 *
 * <p>The path depends only on the inputs, so the same problem always gives the same answer and the
 * same iteration count.
 */
public final class BracketedNewtonSolver {

    public static final int DEFAULT_MAX_ITERATIONS = 200;
    public static final double MIN_BRACKET_WIDTH = 1e-14;

    private final int maxIterations;

    public BracketedNewtonSolver() {
        this(DEFAULT_MAX_ITERATIONS);
    }

    public BracketedNewtonSolver(int maxIterations) {
        if (maxIterations < 1) {
            throw new IllegalArgumentException("maxIterations must be at least 1, got " + maxIterations);
        }
        this.maxIterations = maxIterations;
    }

    /**
     * Solves f(x) = 0. The function must have opposite signs at {@code lower} and {@code upper}.
     * A start outside the bracket is replaced by the bracket midpoint.
     *
     * @throws IllegalArgumentException if the root is not bracketed
     * @throws BondForgeException       with SOLVER_DID_NOT_CONVERGE after too many steps
     */
    public SolverResult solve(SolverFunction function, double lower, double upper, double start,
            double valueTolerance, double xTolerance) {
        checkArguments(lower, upper, valueTolerance, xTolerance);
        double lowerValue = evaluate(function, lower).value();
        double upperValue = evaluate(function, upper).value();
        if (lowerValue == 0) {
            return new SolverResult(lower, 0);
        }
        if (upperValue == 0) {
            return new SolverResult(upper, 0);
        }
        if (StrictMath.signum(lowerValue) == StrictMath.signum(upperValue)) {
            throw new IllegalArgumentException("The root is not inside [" + lower + ", " + upper + "]");
        }

        double x = (start > lower && start < upper) ? start : 0.5 * (lower + upper);
        ValueAndSlope current = evaluate(function, x);
        int iterations = 0;
        while (!converged(current, valueTolerance, xTolerance) && upper - lower >= MIN_BRACKET_WIDTH) {
            if (iterations == maxIterations) {
                throw new BondForgeException(ErrorCode.SOLVER_DID_NOT_CONVERGE, "Solver stopped after "
                        + iterations + " iterations with the root between " + lower + " and " + upper);
            }
            iterations++;
            if (StrictMath.signum(current.value()) == StrictMath.signum(lowerValue)) {
                lower = x;
                lowerValue = current.value();
            } else {
                upper = x;
            }
            double newton = x - current.value() / current.slope();
            ValueAndSlope atNewton = (newton > lower && newton < upper) ? evaluate(function, newton) : null;
            if (atNewton != null && StrictMath.abs(atNewton.value()) < StrictMath.abs(current.value())) {
                x = newton;
                current = atNewton;
            } else {
                x = 0.5 * (lower + upper);
                current = evaluate(function, x);
            }
        }
        return new SolverResult(x, iterations);
    }

    /** Small value, and a Newton step (the estimated distance to the root) that is small too. */
    private static boolean converged(ValueAndSlope point, double valueTolerance, double xTolerance) {
        return StrictMath.abs(point.value()) < valueTolerance
                && StrictMath.abs(point.value()) < xTolerance * StrictMath.abs(point.slope());
    }

    private static void checkArguments(double lower, double upper, double valueTolerance, double xTolerance) {
        if (!Double.isFinite(lower) || !Double.isFinite(upper) || !(lower < upper)) {
            throw new IllegalArgumentException("Bracket must be finite with lower < upper, got [" + lower + ", " + upper + "]");
        }
        if (!(valueTolerance > 0) || !(xTolerance > 0)) {
            throw new IllegalArgumentException(
                    "tolerances must be greater than 0, got " + valueTolerance + " and " + xTolerance);
        }
    }

    /** Calls the function and refuses a NaN or infinite answer, which would stop the loop silently. */
    private static ValueAndSlope evaluate(SolverFunction function, double x) {
        ValueAndSlope result = function.evaluate(x);
        if (!Double.isFinite(result.value())) {
            throw new IllegalStateException("Function value is not finite at x = " + x);
        }
        return result;
    }
}
