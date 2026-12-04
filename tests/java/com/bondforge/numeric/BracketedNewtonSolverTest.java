package com.bondforge.numeric;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class BracketedNewtonSolverTest {

    private final BracketedNewtonSolver solver = new BracketedNewtonSolver();

    @Test
    @DisplayName("Finds the square root of 2 with Newton steps in a few iterations")
    void squareRoot() {
        SolverFunction f = x -> new ValueAndSlope(x * x - 2, 2 * x);

        SolverResult result = solver.solve(f, 0, 2, 1, 1e-14, 1e-14);

        assertThat(result.root()).isCloseTo(StrictMath.sqrt(2), within(1e-14));
        assertThat(result.iterations()).isBetween(1, 6);
    }

    @Test
    @DisplayName("Falls back to bisection when Newton would jump out of the bracket")
    void bisectionFallback() {
        // atan is flat far from 0, so a Newton step from x = 10 lands far outside [-1, 20].
        SolverFunction f = x -> new ValueAndSlope(StrictMath.atan(x), 1 / (1 + x * x));

        SolverResult result = solver.solve(f, -1, 20, 10, 1e-15, 1e-14);

        assertThat(result.root()).isCloseTo(0, within(1e-14));
    }

    @Test
    @DisplayName("Works when the slope is zero at the start point")
    void zeroSlope() {
        SolverFunction f = x -> new ValueAndSlope(x * x * x - 0.001, 3 * x * x);

        SolverResult result = solver.solve(f, -1, 1, 0, 1e-15, 1e-14);

        assertThat(result.root()).isCloseTo(0.1, within(1e-12));
    }

    @Test
    @DisplayName("A bracket end that is already a root is returned with 0 iterations")
    void rootAtBracketEnd() {
        SolverFunction f = x -> new ValueAndSlope(x - 1, 1);

        assertThat(solver.solve(f, 1, 3, 2, 1e-12, 1e-14)).isEqualTo(new SolverResult(1, 0));
        assertThat(solver.solve(f, -1, 1, 0, 1e-12, 1e-14)).isEqualTo(new SolverResult(1, 0));
    }

    @Test
    @DisplayName("On a flat function a small value is not enough: the x tolerance keeps the root accurate")
    void flatFunctionNeedsXTolerance() {
        // Slope 0.001: |f| < 1e-10 alone would accept any x within 1e-7 of the root.
        SolverFunction flat = x -> new ValueAndSlope(0.001 * (StrictMath.exp(x - 0.3) - 1), 0.001 * StrictMath.exp(x - 0.3));

        SolverResult result = solver.solve(flat, -1, 2, 1.5, 1e-10, 1e-12);

        assertThat(result.root()).isCloseTo(0.3, within(1e-12));
    }

    @Test
    @DisplayName("Same input gives the same root and the same iteration count")
    void deterministic() {
        SolverFunction f = x -> new ValueAndSlope(StrictMath.exp(x) - 3, StrictMath.exp(x));

        SolverResult first = solver.solve(f, -5, 5, 4, 1e-13, 1e-14);
        SolverResult second = solver.solve(f, -5, 5, 4, 1e-13, 1e-14);

        assertThat(second).isEqualTo(first);
    }

    @Test
    @DisplayName("Too few iterations gives SOLVER_DID_NOT_CONVERGE with the last bracket")
    void notConverged() {
        BracketedNewtonSolver limited = new BracketedNewtonSolver(3);
        // A step function has no point where |f| is small, so only bracket width could stop it.
        SolverFunction step = x -> new ValueAndSlope(x < 0.3 ? -1 : 1, 0);

        assertThatThrownBy(() -> limited.solve(step, 0, 1, 0.5, 1e-12, 1e-14))
                .isInstanceOf(BondForgeException.class)
                .hasMessageContaining("after 3 iterations")
                .extracting(e -> ((BondForgeException) e).code())
                .isEqualTo(ErrorCode.SOLVER_DID_NOT_CONVERGE);
    }

    @Test
    @DisplayName("A discontinuous function stops when the bracket is narrower than 1e-14")
    void stopsOnBracketWidth() {
        SolverFunction step = x -> new ValueAndSlope(x < 0.3 ? -1 : 1, 0);

        SolverResult result = solver.solve(step, 0, 1, 0.5, 1e-12, 1e-14);

        assertThat(result.root()).isCloseTo(0.3, within(1e-13));
    }

    @Test
    @DisplayName("Bad arguments are rejected")
    void badArguments() {
        SolverFunction f = x -> new ValueAndSlope(x, 1);

        assertThatThrownBy(() -> solver.solve(f, 1, 2, 1.5, 1e-12, 1e-14)).hasMessageContaining("not inside");
        assertThatThrownBy(() -> solver.solve(f, 2, 1, 1.5, 1e-12, 1e-14)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> solver.solve(f, -1, 1, 0.5, 0, 1e-14)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new BracketedNewtonSolver(0)).isInstanceOf(IllegalArgumentException.class);
        SolverFunction broken = x -> new ValueAndSlope(Double.NaN, 1);
        assertThatThrownBy(() -> solver.solve(broken, -1, 1, 0, 1e-12, 1e-14)).isInstanceOf(IllegalStateException.class);
    }
}
