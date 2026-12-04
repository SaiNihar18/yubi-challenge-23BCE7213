package com.bondforge.daycount;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bondforge.domain.DayCountConvention;
import com.bondforge.domain.ReferencePeriod;
import com.bondforge.domain.Frequency;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class ActualActualIcmaTest {

    private static final DayCounter ICMA = DayCounters.of(DayCountConvention.ACT_ACT_ICMA);

    /** Regular semi-annual period, 15 Jan to 15 Jul 2026, 181 actual days. */
    private static final ReferencePeriod JAN_TO_JUL =
            new ReferencePeriod(d(2026, 1, 15), d(2026, 7, 15), Frequency.SEMI_ANNUAL, false);

    @Test
    @DisplayName("A full regular period is exactly 1/f, whatever its number of days")
    void fullRegularPeriod() {
        ReferencePeriod julToJan = new ReferencePeriod(d(2025, 7, 15), d(2026, 1, 15), Frequency.SEMI_ANNUAL, false);
        ReferencePeriod quarter = new ReferencePeriod(d(2026, 1, 15), d(2026, 4, 15), Frequency.QUARTERLY, false);

        assertThat(ICMA.yearFraction(d(2026, 1, 15), d(2026, 7, 15), JAN_TO_JUL)).isEqualByComparingTo("0.5");
        assertThat(ICMA.yearFraction(d(2025, 7, 15), d(2026, 1, 15), julToJan)).isEqualByComparingTo("0.5");
        assertThat(ICMA.yearFraction(d(2026, 1, 15), d(2026, 4, 15), quarter)).isEqualByComparingTo("0.25");
    }

    @Test
    @DisplayName("Part of a period is actual days over f times the period length")
    void partOfPeriod() {
        assertThat(ICMA.yearFraction(d(2026, 1, 15), d(2026, 3, 10), JAN_TO_JUL))
                .isEqualByComparingTo(ratio(54, 2 * 181));
        assertThat(ICMA.days(d(2026, 1, 15), d(2026, 3, 10))).isEqualTo(54);
    }

    @Test
    @DisplayName("Short first stub is measured against the full notional period")
    void shortStub() {
        assertThat(ICMA.yearFraction(d(2026, 3, 1), d(2026, 7, 15), JAN_TO_JUL))
                .isEqualByComparingTo(ratio(136, 2 * 181));
    }

    @Test
    @DisplayName("Long first stub adds one fraction per notional period")
    void longStub() {
        BigDecimal expected = new BigDecimal("0.5").add(ratio(75, 2 * 184));

        assertThat(ICMA.yearFraction(d(2025, 11, 1), d(2026, 7, 15), JAN_TO_JUL)).isEqualByComparingTo(expected);
    }

    @Test
    @DisplayName("Accrued interest inside the early part of a long stub")
    void accruedInsideLongStub() {
        assertThat(ICMA.yearFraction(d(2025, 11, 1), d(2025, 12, 1), JAN_TO_JUL))
                .isEqualByComparingTo(ratio(30, 2 * 184));
    }

    @Test
    @DisplayName("A stub spanning three full notional periods is exactly 1.5 years")
    void threePeriodStub() {
        assertThat(ICMA.yearFraction(d(2025, 1, 15), d(2026, 7, 15), JAN_TO_JUL)).isEqualByComparingTo("1.5");
    }

    @Test
    @DisplayName("Long stub with EOM counts notional periods on month ends")
    void longStubEndOfMonth() {
        ReferencePeriod eom = new ReferencePeriod(d(2028, 8, 31), d(2029, 2, 28), Frequency.SEMI_ANNUAL, true);
        ReferencePeriod noEom = new ReferencePeriod(d(2028, 8, 31), d(2029, 2, 28), Frequency.SEMI_ANNUAL, false);

        assertThat(ICMA.yearFraction(d(2028, 5, 31), d(2029, 2, 28), eom)).isEqualByComparingTo("0.75");
        assertThat(ICMA.yearFraction(d(2028, 5, 31), d(2029, 2, 28), noEom))
                .isEqualByComparingTo(new BigDecimal("0.5").add(ratio(92, 2 * 185)));
    }

    @Test
    @DisplayName("Zero length range gives 0")
    void zeroLength() {
        assertThat(ICMA.yearFraction(d(2026, 3, 10), d(2026, 3, 10), JAN_TO_JUL)).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("Missing reference period, end after the period, and reversed dates are rejected")
    void invalidUse() {
        assertThatThrownBy(() -> ICMA.yearFraction(d(2026, 1, 15), d(2026, 3, 10), null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("reference period");
        assertThatThrownBy(() -> ICMA.yearFraction(d(2026, 1, 15), d(2026, 7, 16), JAN_TO_JUL))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("after the reference period end");
        assertThatThrownBy(() -> ICMA.yearFraction(d(2026, 3, 10), d(2026, 3, 9), JAN_TO_JUL))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Reference period must be in order and shorter than two coupon periods")
    void referencePeriodValidation() {
        assertThatThrownBy(() -> new ReferencePeriod(d(2026, 7, 15), d(2026, 7, 15), Frequency.SEMI_ANNUAL, false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ReferencePeriod(d(2025, 7, 15), d(2026, 7, 15), Frequency.SEMI_ANNUAL, false))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("shorter than two");
        assertThatThrownBy(() -> new ReferencePeriod(null, d(2026, 7, 15), Frequency.SEMI_ANNUAL, false))
                .isInstanceOf(NullPointerException.class);
    }

    private static BigDecimal ratio(long numerator, long denominator) {
        return BigDecimal.valueOf(numerator).divide(BigDecimal.valueOf(denominator), MathContext.DECIMAL128);
    }

    private static LocalDate d(int year, int month, int day) {
        return LocalDate.of(year, month, day);
    }
}
