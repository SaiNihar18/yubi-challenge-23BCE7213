package com.bondforge.domain;

import com.bondforge.calendar.BusinessDayConvention;
import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * The term sheet of a fixed-coupon bullet bond: everything needed to build its cash flows.
 *
 * <p>The record checks every rule when it is created, so an invalid bond can never exist. A bad
 * value gives a {@link BondForgeException} with code {@link ErrorCode#INVALID_BOND_TERMS}.
 *
 * <p>Rates are decimals ({@code 0.0725} means 7.25%). A zero coupon bond is simply a bond with
 * {@code couponRate = 0}. Amounts are stored without trailing zeros, so {@code 100} and
 * {@code 100.00} give equal records.
 *
 * @param bondId                our identifier, 1 to 32 characters
 * @param isin                  optional ISIN, at most 12 characters, null when absent
 * @param faceValue             principal repaid at maturity, greater than 0
 * @param couponRate            annual coupon rate as a decimal, from 0 to 1
 * @param frequency             coupons per year
 * @param dayCount              day count convention for coupons and accrued interest
 * @param issueDate             date interest starts to accrue
 * @param maturityDate          date the principal is repaid, after the issue date, at most 100 years later
 * @param firstCouponDate       optional first coupon date for an irregular first period, null when absent;
 *                              must be a coupon date counted back from maturity
 * @param businessDayConvention how payment dates move off holidays
 * @param calendarId            holiday calendar used for payment and settlement dates
 * @param endOfMonth            true if coupon dates stick to month ends when maturity is a month end
 * @param settlementLagDays     business days from trade to settlement, 0 to 5
 */
public record BondTerms(
        String bondId,
        String isin,
        BigDecimal faceValue,
        BigDecimal couponRate,
        Frequency frequency,
        DayCountConvention dayCount,
        LocalDate issueDate,
        LocalDate maturityDate,
        LocalDate firstCouponDate,
        BusinessDayConvention businessDayConvention,
        String calendarId,
        boolean endOfMonth,
        int settlementLagDays) {

    public static final int MAX_BOND_ID_LENGTH = 32;
    public static final int MAX_ISIN_LENGTH = 12;
    public static final int MAX_CALENDAR_ID_LENGTH = 32;
    public static final int MAX_SETTLEMENT_LAG_DAYS = 5;
    /** Longest allowed term. Century bonds exist; longer terms would only make huge schedules. */
    public static final int MAX_TERM_YEARS = 100;

    public BondTerms {
        requireText(bondId, "bondId", MAX_BOND_ID_LENGTH);
        if (isin != null) {
            requireText(isin, "isin", MAX_ISIN_LENGTH);
        }
        requirePresent(faceValue, "faceValue");
        requirePresent(couponRate, "couponRate");
        requirePresent(frequency, "frequency");
        requirePresent(dayCount, "dayCount");
        requirePresent(businessDayConvention, "businessDayConvention");
        requireText(calendarId, "calendarId", MAX_CALENDAR_ID_LENGTH);

        faceValue = faceValue.stripTrailingZeros();
        couponRate = couponRate.stripTrailingZeros();
        checkAmounts(faceValue, couponRate);
        checkDates(issueDate, maturityDate, firstCouponDate);
        if (firstCouponDate != null) {
            checkFirstCouponOnCycle(firstCouponDate, maturityDate, frequency, endOfMonth);
        }
        check(settlementLagDays >= 0 && settlementLagDays <= MAX_SETTLEMENT_LAG_DAYS,
                "settlementLagDays must be from 0 to " + MAX_SETTLEMENT_LAG_DAYS + ", got " + settlementLagDays);
    }

    /** True when the bond pays no coupons, only the face value at maturity. */
    public boolean isZeroCoupon() {
        return couponRate.signum() == 0;
    }

    private static void checkAmounts(BigDecimal faceValue, BigDecimal couponRate) {
        check(faceValue.signum() > 0, "faceValue must be greater than 0, got " + faceValue.toPlainString());
        check(couponRate.signum() >= 0, "couponRate must not be negative, got " + couponRate.toPlainString());
        check(couponRate.compareTo(BigDecimal.ONE) <= 0, "couponRate must be at most 1, got "
                + couponRate.toPlainString() + ": use a decimal, for example 0.0725 for 7.25%");
    }

    private static void checkDates(LocalDate issueDate, LocalDate maturityDate, LocalDate firstCouponDate) {
        requirePresent(issueDate, "issueDate");
        requirePresent(maturityDate, "maturityDate");
        check(maturityDate.isAfter(issueDate),
                "maturityDate " + maturityDate + " must be after issueDate " + issueDate);
        check(!maturityDate.isAfter(issueDate.plusYears(MAX_TERM_YEARS)),
                "maturityDate " + maturityDate + " is more than " + MAX_TERM_YEARS + " years after issueDate " + issueDate);
        if (firstCouponDate != null) {
            check(firstCouponDate.isAfter(issueDate) && !firstCouponDate.isAfter(maturityDate),
                    "firstCouponDate " + firstCouponDate + " must be after issueDate " + issueDate
                            + " and on or before maturityDate " + maturityDate);
        }
    }

    /**
     * Coupon dates are counted backward from maturity, so the first coupon date must be one of
     * those dates. Otherwise the regular periods could not end exactly on it.
     */
    private static void checkFirstCouponOnCycle(
            LocalDate firstCouponDate, LocalDate maturityDate, Frequency frequency, boolean endOfMonth) {
        int periods = 0;
        LocalDate cycleDate = maturityDate;
        while (cycleDate.isAfter(firstCouponDate)) {
            periods++;
            cycleDate = frequency.periodsBefore(maturityDate, periods, endOfMonth);
        }
        if (!cycleDate.equals(firstCouponDate)) {
            LocalDate later = frequency.periodsBefore(maturityDate, periods - 1, endOfMonth);
            throw new BondForgeException(ErrorCode.INVALID_BOND_TERMS, "firstCouponDate " + firstCouponDate + " is not a coupon date counted back from maturity "
                    + maturityDate + "; the nearest coupon dates are " + cycleDate + " and " + later);
        }
    }

    private static void requireText(String value, String field, int maxLength) {
        requirePresent(value, field);
        check(!value.isBlank(), field + " must not be blank");
        check(value.length() <= maxLength,
                field + " must be at most " + maxLength + " characters, got " + value.length());
    }

    private static void requirePresent(Object value, String field) {
        check(value != null, field + " is required");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new BondForgeException(ErrorCode.INVALID_BOND_TERMS, message);
        }
    }
}
