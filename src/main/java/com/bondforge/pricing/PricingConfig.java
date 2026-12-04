package com.bondforge.pricing;

import java.util.Objects;

/**
 * Settings of the pricing engine.
 *
 * @param minYield      lowest yield the solver searches, above -1 so {@code 1 + y/f} stays positive
 * @param maxYield      highest yield the solver searches
 * @param engineVersion version written into every result
 */
public record PricingConfig(double minYield, double maxYield, String engineVersion) {

    public static final double DEFAULT_MIN_YIELD = -0.5;
    public static final double DEFAULT_MAX_YIELD = 2.0;

    public PricingConfig {
        Objects.requireNonNull(engineVersion, "engineVersion");
        if (!Double.isFinite(minYield) || !Double.isFinite(maxYield) || minYield <= -1 || minYield >= maxYield) {
            throw new IllegalArgumentException(
                    "Yield range must be finite with -1 < minYield < maxYield, got [" + minYield + ", " + maxYield + "]");
        }
        if (engineVersion.isBlank()) {
            throw new IllegalArgumentException("engineVersion must not be blank");
        }
    }

    /** Default range [-0.5, 2.0] with the given version. */
    public static PricingConfig withDefaults(String engineVersion) {
        return new PricingConfig(DEFAULT_MIN_YIELD, DEFAULT_MAX_YIELD, engineVersion);
    }
}
