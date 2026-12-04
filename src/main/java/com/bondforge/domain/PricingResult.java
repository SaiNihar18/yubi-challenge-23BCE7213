package com.bondforge.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Everything the engine reports for one priced bond. All numbers are already rounded for output.
 *
 * <p>Prices are per 100 face. {@code dirtyPrice = cleanPrice + accruedInterest} holds exactly,
 * because the clean price is derived from the two rounded values.
 *
 * @param bondId           the bond
 * @param settlementDate   the date the price applies to
 * @param method           how the price was obtained
 * @param cleanPrice       price without accrued interest, 6 decimals
 * @param accruedInterest  interest accrued since the last coupon, 6 decimals
 * @param dirtyPrice       price the buyer pays, per 100 face, 6 decimals
 * @param accruedAmount    accrued interest for the bond's real face value, 6 decimals
 * @param settlementAmount dirty price for the bond's real face value, 6 decimals
 * @param yield            annual yield compounded at the coupon frequency, decimal, 8 decimals
 * @param macaulayDuration weighted average time to the cash flows, years, 6 decimals
 * @param modifiedDuration percentage price change per unit yield change, 6 decimals
 * @param convexity        curvature of price against yield, 6 decimals
 * @param dv01             price change per 100 face for a 1 basis point yield move, 8 decimals
 * @param yieldElasticity  percentage price change per percentage yield change, 6 decimals
 * @param solverIterations yield solver steps; 0 when the yield was given
 * @param curve            curve used and z-spread, or null when no curve was used
 * @param engineVersion    version of the engine that produced the result
 */
public record PricingResult(
        String bondId,
        LocalDate settlementDate,
        PricingMethod method,
        BigDecimal cleanPrice,
        BigDecimal accruedInterest,
        BigDecimal dirtyPrice,
        BigDecimal accruedAmount,
        BigDecimal settlementAmount,
        BigDecimal yield,
        BigDecimal macaulayDuration,
        BigDecimal modifiedDuration,
        BigDecimal convexity,
        BigDecimal dv01,
        BigDecimal yieldElasticity,
        int solverIterations,
        CurveAnalysis curve,
        String engineVersion) {
}
