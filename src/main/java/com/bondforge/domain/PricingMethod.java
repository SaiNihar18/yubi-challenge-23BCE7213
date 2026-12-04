package com.bondforge.domain;

/** How a price was obtained. Stored with every result so it can be reproduced. */
public enum PricingMethod {
    /** Price computed from a given yield. */
    FROM_YIELD,
    /** Yield solved from a given clean price. */
    FROM_PRICE,
    /** Price computed from a zero curve (Phase 4). */
    FROM_CURVE
}
