package com.bondforge.demand;

import java.math.BigDecimal;

/**
 * Elasticity between two neighbouring observed prices, using the midpoint formula.
 *
 * @param lowerPrice the lower of the two prices
 * @param upperPrice the higher of the two prices
 * @param elasticity percentage change of quantity divided by percentage change of price, 6 decimals
 */
public record ArcElasticity(BigDecimal lowerPrice, BigDecimal upperPrice, BigDecimal elasticity) {
}
