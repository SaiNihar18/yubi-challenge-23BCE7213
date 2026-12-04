package com.bondforge.domain;

import static com.bondforge.domain.BondTermsBuilder.aBond;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class BondTermsTest {

    private static final LocalDate ISSUE = LocalDate.of(2026, 1, 15);
    private static final LocalDate MATURITY = LocalDate.of(2031, 1, 15);

    @Test
    @DisplayName("A valid bond is created with all its fields")
    void validBond() {
        BondTerms bond = aBond().isin("INE000000001").build();

        assertThat(bond.bondId()).isEqualTo("TEST-BOND");
        assertThat(bond.isin()).isEqualTo("INE000000001");
        assertThat(bond.faceValue()).isEqualByComparingTo("100");
        assertThat(bond.couponRate()).isEqualByComparingTo("0.06");
        assertThat(bond.frequency()).isEqualTo(Frequency.SEMI_ANNUAL);
        assertThat(bond.firstCouponDate()).isNull();
        assertThat(bond.isZeroCoupon()).isFalse();
    }

    @Test
    @DisplayName("A zero coupon bond is just a bond with coupon rate 0")
    void zeroCoupon() {
        assertThat(aBond().couponRate("0").build().isZeroCoupon()).isTrue();
        assertThat(aBond().couponRate("0.00").build().isZeroCoupon()).isTrue();
    }

    @Test
    @DisplayName("Amounts written with different trailing zeros give equal bonds")
    void trailingZerosDoNotMatter() {
        BondTerms plain = aBond().faceValue("100").couponRate("0.06").build();
        BondTerms padded = aBond().faceValue("100.000000").couponRate("0.0600").build();

        assertThat(padded).isEqualTo(plain);
        assertThat(padded.hashCode()).isEqualTo(plain.hashCode());
    }

    @Test
    @DisplayName("Boundary values are accepted")
    void boundariesAccepted() {
        aBond().couponRate("1").build();
        aBond().settlementLagDays(0).build();
        aBond().settlementLagDays(5).build();
        aBond().bondId("X".repeat(32)).build();
        aBond().firstCouponDate(MATURITY).build();
        aBond().issueDate(LocalDate.of(2026, 7, 14)).firstCouponDate(LocalDate.of(2026, 7, 15)).build();
        aBond().maturityDate(ISSUE.plusDays(1)).build();
        aBond().maturityDate(ISSUE.plusYears(100)).build();
    }

    @Test
    @DisplayName("Term longer than 100 years is rejected")
    void termTooLong() {
        assertRejected(aBond().maturityDate(ISSUE.plusYears(100).plusDays(1)), "more than 100 years");
    }

    @Test
    @DisplayName("First coupon date must be a coupon date counted back from maturity")
    void firstCouponOnCycle() {
        assertRejected(aBond().firstCouponDate(LocalDate.of(2026, 8, 1)),
                "nearest coupon dates are 2026-07-15 and 2027-01-15");
        aBond().firstCouponDate(LocalDate.of(2027, 1, 15)).build();
    }

    @Test
    @DisplayName("With the EOM rule the first coupon date must be a month end too")
    void firstCouponOnCycleWithEndOfMonth() {
        BondTermsBuilder monthEndBond = aBond().issueDate(LocalDate.of(2027, 12, 1))
                .maturityDate(LocalDate.of(2030, 8, 31)).endOfMonth(true);

        monthEndBond.firstCouponDate(LocalDate.of(2028, 2, 29)).build();
        assertRejected(monthEndBond.firstCouponDate(LocalDate.of(2028, 2, 28)), "firstCouponDate");
    }

    @Test
    @DisplayName("Coupon given as a percentage is rejected with a hint to use a decimal")
    void couponAsPercentage() {
        assertRejected(aBond().couponRate("7.25"), "use a decimal, for example 0.0725 for 7.25%");
    }

    @Test
    @DisplayName("Negative coupon is rejected")
    void negativeCoupon() {
        assertRejected(aBond().couponRate("-0.01"), "couponRate must not be negative");
    }

    @Test
    @DisplayName("Face value must be greater than zero")
    void faceValueMustBePositive() {
        assertRejected(aBond().faceValue("0"), "faceValue must be greater than 0");
        assertRejected(aBond().faceValue("-100"), "faceValue must be greater than 0");
    }

    @Test
    @DisplayName("Bond id must be present, not blank and at most 32 characters")
    void bondIdRules() {
        assertRejected(aBond().bondId(null), "bondId is required");
        assertRejected(aBond().bondId("  "), "bondId must not be blank");
        assertRejected(aBond().bondId("X".repeat(33)), "bondId must be at most 32 characters");
    }

    @Test
    @DisplayName("ISIN is optional, but when given it must not be blank or too long")
    void isinRules() {
        assertRejected(aBond().isin(""), "isin must not be blank");
        assertRejected(aBond().isin("X".repeat(13)), "isin must be at most 12 characters");
    }

    @Test
    @DisplayName("Calendar id must be present and at most 32 characters")
    void calendarIdRules() {
        assertRejected(aBond().calendarId(null), "calendarId is required");
        assertRejected(aBond().calendarId(" "), "calendarId must not be blank");
        assertRejected(aBond().calendarId("C".repeat(33)), "calendarId must be at most 32 characters");
    }

    @Test
    @DisplayName("Maturity must be after issue")
    void maturityAfterIssue() {
        assertRejected(aBond().maturityDate(ISSUE), "must be after issueDate");
        assertRejected(aBond().maturityDate(ISSUE.minusDays(1)), "must be after issueDate");
    }

    @Test
    @DisplayName("First coupon date must be after issue and on or before maturity")
    void firstCouponDateRules() {
        assertRejected(aBond().firstCouponDate(ISSUE), "firstCouponDate");
        assertRejected(aBond().firstCouponDate(ISSUE.minusDays(1)), "firstCouponDate");
        assertRejected(aBond().firstCouponDate(MATURITY.plusDays(1)), "firstCouponDate");
    }

    @Test
    @DisplayName("Settlement lag must be from 0 to 5 business days")
    void settlementLagRules() {
        assertRejected(aBond().settlementLagDays(-1), "settlementLagDays must be from 0 to 5");
        assertRejected(aBond().settlementLagDays(6), "settlementLagDays must be from 0 to 5");
    }

    @Test
    @DisplayName("Every required field is checked for null")
    void requiredFields() {
        assertRejected(aBond().faceValue(null), "faceValue is required");
        assertRejected(aBond().couponRate(null), "couponRate is required");
        assertRejected(aBond().frequency(null), "frequency is required");
        assertRejected(aBond().dayCount(null), "dayCount is required");
        assertRejected(aBond().issueDate(null), "issueDate is required");
        assertRejected(aBond().maturityDate(null), "maturityDate is required");
        assertRejected(aBond().businessDayConvention(null), "businessDayConvention is required");
    }

    private static void assertRejected(BondTermsBuilder builder, String expectedMessagePart) {
        assertThatThrownBy(builder::build)
                .isInstanceOf(BondForgeException.class)
                .hasMessageContaining(expectedMessagePart)
                .extracting(e -> ((BondForgeException) e).code())
                .isEqualTo(ErrorCode.INVALID_BOND_TERMS);
    }
}
