package com.bondforge.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * One coupon period of a bond and the money paid at its end.
 *
 * <p>Interest accrues from {@code accrualStart} to {@code accrualEnd}. These two dates are
 * unadjusted (they may fall on a weekend). Only {@code paymentDate} is moved to a business day.
 * This is the normal bond convention: a coupon does not grow because its payment slips to Monday.
 *
 * <p>Amounts are per 100 of face value. Use {@link Schedule#forFace} for the bond's real face value.
 *
 * @param accrualStart start of the period, unadjusted
 * @param accrualEnd   end of the period (the coupon date), unadjusted
 * @param reference    regular period used by ACT/ACT ICMA; for a stub, the notional regular period
 * @param paymentDate  accrualEnd moved by the business day convention
 * @param coupon       coupon paid, per 100 face: {@code 100 x couponRate x yearFraction}
 * @param principal    principal paid, per 100 face: 100 on the last period, otherwise 0
 * @param stub         true if this is an irregular first period (short or long)
 */
public record CashFlow(
        LocalDate accrualStart,
        LocalDate accrualEnd,
        ReferencePeriod reference,
        LocalDate paymentDate,
        BigDecimal coupon,
        BigDecimal principal,
        boolean stub) {

    public CashFlow {
        Objects.requireNonNull(accrualStart, "accrualStart");
        Objects.requireNonNull(accrualEnd, "accrualEnd");
        Objects.requireNonNull(reference, "reference");
        Objects.requireNonNull(paymentDate, "paymentDate");
        Objects.requireNonNull(coupon, "coupon");
        Objects.requireNonNull(principal, "principal");
        if (!accrualEnd.isAfter(accrualStart)) {
            throw new IllegalArgumentException("accrualEnd " + accrualEnd + " must be after accrualStart " + accrualStart);
        }
        if (coupon.signum() < 0 || principal.signum() < 0) {
            throw new IllegalArgumentException("cash flow amounts must not be negative");
        }
    }

    /** Coupon plus principal, per 100 face. */
    public BigDecimal total() {
        return coupon.add(principal);
    }
}
