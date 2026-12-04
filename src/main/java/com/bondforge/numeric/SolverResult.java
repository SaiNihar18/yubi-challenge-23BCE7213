package com.bondforge.numeric;

/**
 * The root found by the solver and how many steps it took.
 *
 * @param root       x where the function is (close enough to) zero
 * @param iterations number of steps after the starting point; 0 if a bracket end was already a root
 */
public record SolverResult(double root, int iterations) {
}
