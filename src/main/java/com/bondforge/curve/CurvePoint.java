package com.bondforge.curve;

/**
 * One point of a zero curve.
 *
 * @param tenorYears time from the curve date, in years
 * @param zeroRate   continuously compounded zero rate, as a decimal ({@code 0.07} means 7%)
 */
public record CurvePoint(double tenorYears, double zeroRate) {
}
