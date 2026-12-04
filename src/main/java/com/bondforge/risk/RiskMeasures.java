package com.bondforge.risk;

/**
 * Price sensitivity measures at one yield, at full precision (not rounded).
 *
 * @param dirtyPrice       dirty price per 100 face
 * @param macaulayDuration weighted average time to the cash flows, in years
 * @param modifiedDuration Macaulay duration / (1 + y/f)
 * @param convexity        second derivative of price with respect to yield, divided by price
 * @param dv01             price change per 100 face for a 1 basis point yield change
 * @param yieldElasticity  percentage price change for a 1% relative change in yield
 */
public record RiskMeasures(
        double dirtyPrice,
        double macaulayDuration,
        double modifiedDuration,
        double convexity,
        double dv01,
        double yieldElasticity) {
}
