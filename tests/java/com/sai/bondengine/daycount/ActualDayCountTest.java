package com.sai.bondengine.daycount;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sai.bondengine.domain.DayCountConvention;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Tests for ACT/360, ACT/365 Fixed and ACT/ACT ISDA. */
@Tag("unit")
class ActualDayCountTest {

    private static final DayCounter ACT_360 = DayCounters.of(DayCountConvention.ACT_360);
    private static final DayCounter ACT_365F = DayCounters.of(DayCountConvention.ACT_365_FIXED);
    private static final DayCounter ISDA = DayCounters.of(DayCountConvention.ACT_ACT_ISDA);

    @Test
    @DisplayName("Worked example 3: 15 Jan to 10 Mar 2026 is 54 actual days, ACT/365F accrued 0.887671")
    void accruedInterestActual() {
        LocalDate start = d(2026, 1, 15);
        LocalDate end = d(2026, 3, 10);
        BigDecimal accrued = new BigDecimal("100").multiply(new BigDecimal("0.06"))
                .multiply(ACT_365F.yearFraction(start, end, null))
                .setScale(6, RoundingMode.HALF_EVEN);

        assertThat(ACT_365F.days(start, end)).isEqualTo(54);
        assertThat(accrued).isEqualByComparingTo("0.887671");
        assertThat(ACT_360.yearFraction(start, end, null)).isEqualByComparingTo("0.15");
    }

    @Test
    @DisplayName("Actual days count real calendar days at month ends and in leap years")
    void actualDays() {
        assertThat(ACT_360.days(d(2026, 1, 31), d(2026, 2, 28))).isEqualTo(28);
        assertThat(ACT_360.days(d(2028, 2, 1), d(2028, 3, 1))).isEqualTo(29);
        assertThat(ACT_365F.days(d(2028, 1, 1), d(2029, 1, 1))).isEqualTo(366);
    }

    @Test
    @DisplayName("ACT/360 and ACT/365F year fractions for full years")
    void fullYears() {
        assertThat(ACT_365F.yearFraction(d(2026, 1, 1), d(2027, 1, 1), null)).isEqualByComparingTo("1");
        assertThat(ACT_365F.yearFraction(d(2028, 1, 1), d(2029, 1, 1), null)).isEqualByComparingTo(ratio(366, 365));
        assertThat(ACT_360.yearFraction(d(2026, 1, 1), d(2027, 1, 1), null)).isEqualByComparingTo(ratio(365, 360));
    }

    @Test
    @DisplayName("Worked example 6: ACT/ACT ISDA 1 Nov 2027 to 1 Mar 2028 is 61/365 + 60/366 = 0.331058")
    void isdaAcrossLeapYear() {
        BigDecimal fraction = ISDA.yearFraction(d(2027, 11, 1), d(2028, 3, 1), null);

        assertThat(fraction).isEqualByComparingTo(ratio(61, 365).add(ratio(60, 366)));
        assertThat(fraction.setScale(6, RoundingMode.HALF_EVEN)).isEqualByComparingTo("0.331058");
    }

    @Test
    @DisplayName("ACT/ACT ISDA: any full calendar year is exactly 1, two years span is exactly 2")
    void isdaFullYears() {
        assertThat(ISDA.yearFraction(d(2026, 1, 1), d(2027, 1, 1), null)).isEqualByComparingTo("1");
        assertThat(ISDA.yearFraction(d(2028, 1, 1), d(2029, 1, 1), null)).isEqualByComparingTo("1");
        assertThat(ISDA.yearFraction(d(2027, 7, 1), d(2029, 7, 1), null)).isEqualByComparingTo("2");
    }

    @Test
    @DisplayName("ACT/ACT ISDA inside one year: leap year uses 366, other years 365")
    void isdaInsideOneYear() {
        assertThat(ISDA.yearFraction(d(2028, 2, 29), d(2028, 3, 31), null)).isEqualByComparingTo(ratio(31, 366));
        assertThat(ISDA.yearFraction(d(2026, 1, 15), d(2026, 3, 10), null)).isEqualByComparingTo(ratio(54, 365));
        assertThat(ISDA.days(d(2027, 11, 1), d(2028, 3, 1))).isEqualTo(121);
    }

    @Test
    @DisplayName("Same start and end gives 0, reversed dates are rejected")
    void zeroAndReversed() {
        assertThat(ISDA.yearFraction(d(2026, 3, 10), d(2026, 3, 10), null)).isEqualByComparingTo("0");
        assertThat(ACT_360.yearFraction(d(2026, 3, 10), d(2026, 3, 10), null)).isEqualByComparingTo("0");
        assertThatThrownBy(() -> ACT_365F.days(d(2026, 3, 10), d(2026, 3, 9)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ISDA.yearFraction(d(2026, 3, 10), d(2026, 3, 9), null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ACT_360.days(null, d(2026, 3, 9))).isInstanceOf(NullPointerException.class);
    }

    private static BigDecimal ratio(long numerator, long denominator) {
        return BigDecimal.valueOf(numerator).divide(BigDecimal.valueOf(denominator), MathContext.DECIMAL128);
    }

    private static LocalDate d(int year, int month, int day) {
        return LocalDate.of(year, month, day);
    }
}
