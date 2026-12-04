package com.sai.bondengine.domain;

import com.sai.bondengine.calendar.BusinessDayConvention;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Test helper that builds {@link BondTerms} with sensible defaults, so each test only sets the
 * fields it cares about. Default: 6% semi-annual 30/360 bond, 15 Jan 2026 to 15 Jan 2031, T+1.
 */
public final class BondTermsBuilder {

    private String bondId = "TEST-BOND";
    private String isin;
    private BigDecimal faceValue = new BigDecimal("100");
    private BigDecimal couponRate = new BigDecimal("0.06");
    private Frequency frequency = Frequency.SEMI_ANNUAL;
    private DayCountConvention dayCount = DayCountConvention.THIRTY_360_BOND_BASIS;
    private LocalDate issueDate = LocalDate.of(2026, 1, 15);
    private LocalDate maturityDate = LocalDate.of(2031, 1, 15);
    private LocalDate firstCouponDate;
    private BusinessDayConvention businessDayConvention = BusinessDayConvention.FOLLOWING;
    private String calendarId = "WEEKENDS";
    private boolean endOfMonth;
    private int settlementLagDays = 1;

    public static BondTermsBuilder aBond() {
        return new BondTermsBuilder();
    }

    public BondTermsBuilder bondId(String value) {
        bondId = value;
        return this;
    }

    public BondTermsBuilder isin(String value) {
        isin = value;
        return this;
    }

    public BondTermsBuilder faceValue(String value) {
        faceValue = value == null ? null : new BigDecimal(value);
        return this;
    }

    public BondTermsBuilder couponRate(String value) {
        couponRate = value == null ? null : new BigDecimal(value);
        return this;
    }

    public BondTermsBuilder frequency(Frequency value) {
        frequency = value;
        return this;
    }

    public BondTermsBuilder dayCount(DayCountConvention value) {
        dayCount = value;
        return this;
    }

    public BondTermsBuilder issueDate(LocalDate value) {
        issueDate = value;
        return this;
    }

    public BondTermsBuilder maturityDate(LocalDate value) {
        maturityDate = value;
        return this;
    }

    public BondTermsBuilder firstCouponDate(LocalDate value) {
        firstCouponDate = value;
        return this;
    }

    public BondTermsBuilder businessDayConvention(BusinessDayConvention value) {
        businessDayConvention = value;
        return this;
    }

    public BondTermsBuilder calendarId(String value) {
        calendarId = value;
        return this;
    }

    public BondTermsBuilder endOfMonth(boolean value) {
        endOfMonth = value;
        return this;
    }

    public BondTermsBuilder settlementLagDays(int value) {
        settlementLagDays = value;
        return this;
    }

    public BondTerms build() {
        return new BondTerms(bondId, isin, faceValue, couponRate, frequency, dayCount, issueDate,
                maturityDate, firstCouponDate, businessDayConvention, calendarId, endOfMonth, settlementLagDays);
    }
}
