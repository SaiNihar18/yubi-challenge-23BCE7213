package com.bondforge.demand;

import java.math.BigDecimal;

/**
 * A demand observation seen as yield instead of price only.
 *
 * @param price    clean price per 100 face
 * @param yield    yield at that price, decimal, 8 decimals
 * @param quantity quantity demanded
 */
public record YieldDemandPoint(BigDecimal price, BigDecimal yield, BigDecimal quantity) {
}
