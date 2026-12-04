package com.sai.bondengine.domain;

/**
 * The rule a bond uses to turn two dates into a fraction of a year.
 *
 * <p>The formulas live in the {@code daycount} package, one class per value.
 */
public enum DayCountConvention {
    /** 30/360 US bond basis: day 31 becomes 30, the end day only when the start day is 30 or 31. */
    THIRTY_360_BOND_BASIS,
    /** 30E/360 (Eurobond): day 31 always becomes 30. */
    THIRTY_E_360,
    /** Actual days divided by 360. */
    ACT_360,
    /** Actual days divided by 365, even in leap years. */
    ACT_365_FIXED,
    /** Actual days divided by the coupon period length times the frequency (ICMA rule 251). */
    ACT_ACT_ICMA,
    /** Actual days split by calendar year: days in leap years / 366 plus other days / 365. */
    ACT_ACT_ISDA
}
