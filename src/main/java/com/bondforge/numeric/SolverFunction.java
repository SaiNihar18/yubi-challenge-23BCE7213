package com.bondforge.numeric;

/**
 * A function whose root the solver looks for. It returns both the value and the slope, because
 * Newton's method needs the slope.
 */
public interface SolverFunction {

    ValueAndSlope evaluate(double x);
}
