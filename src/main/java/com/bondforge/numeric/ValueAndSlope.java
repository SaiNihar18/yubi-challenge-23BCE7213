package com.bondforge.numeric;

/**
 * A function value and its first derivative at one point.
 *
 * <p>Computing both in one pass is cheaper than two separate calls, because they share the same
 * discount factors.
 *
 * @param value the function value f(x)
 * @param slope the derivative f'(x)
 */
public record ValueAndSlope(double value, double slope) {
}
