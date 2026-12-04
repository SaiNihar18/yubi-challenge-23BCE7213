package com.bondforge.demand;

/** How strongly demand reacts to price, judged by the size of the elasticity {@code |b|}. */
public enum DemandClass {
    /** {@code |b| > 1}: a 1% price change moves demand by more than 1%. */
    ELASTIC,
    /** {@code |b| < 1}: a 1% price change moves demand by less than 1%. */
    INELASTIC,
    /** {@code |b| = 1}. */
    UNIT_ELASTIC
}
