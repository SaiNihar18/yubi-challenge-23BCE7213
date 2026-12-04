package com.sai.bondengine.daycount;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sai.bondengine.domain.DayCountConvention;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Tests for 30/360 Bond Basis and 30E/360, side by side so the differences are easy to see. */
@Tag("unit")
class ThirtyDayCountTest {

    private static final DayCounter BOND_BASIS = DayCounters.of(DayCountConvention.THIRTY_360_BOND_BASIS);
    private static final DayCounter EURO = DayCounters.of(DayCountConvention.THIRTY_E_360);

    @Test
    @DisplayName("Worked example 5: 31 Jan to 31 Mar 2026 is 60 days in both variants")
    void bothDay31() {
        assertThat(BOND_BASIS.days(d(2026, 1, 31), d(2026, 3, 31))).isEqualTo(60);
        assertThat(EURO.days(d(2026, 1, 31), d(2026, 3, 31))).isEqualTo(60);
    }

    @Test
    @DisplayName("Worked example 5: 15 Jan to 31 Mar 2026 is 76 days Bond Basis and 75 days 30E/360")
    void endDay31StartDay15() {
        assertThat(BOND_BASIS.days(d(2026, 1, 15), d(2026, 3, 31))).isEqualTo(76);
        assertThat(EURO.days(d(2026, 1, 15), d(2026, 3, 31))).isEqualTo(75);
    }

    @Test
    @DisplayName("Worked example 3: 15 Jan to 10 Mar 2026 is 55 days, accrued 0.916667 on a 6% bond")
    void accruedInterestDays() {
        LocalDate start = d(2026, 1, 15);
        LocalDate end = d(2026, 3, 10);
        BigDecimal accrued = new BigDecimal("100").multiply(new BigDecimal("0.06"))
                .multiply(BOND_BASIS.yearFraction(start, end, null))
                .setScale(6, RoundingMode.HALF_EVEN);

        assertThat(BOND_BASIS.days(start, end)).isEqualTo(55);
        assertThat(accrued).isEqualByComparingTo("0.916667");
    }

    @Test
    @DisplayName("Day 31 start with day 30 end, and day 30 start with day 31 end")
    void day30And31Pairs() {
        assertThat(BOND_BASIS.days(d(2026, 5, 31), d(2026, 6, 30))).isEqualTo(30);
        assertThat(EURO.days(d(2026, 5, 31), d(2026, 6, 30))).isEqualTo(30);
        assertThat(BOND_BASIS.days(d(2026, 4, 30), d(2026, 5, 31))).isEqualTo(30);
        assertThat(EURO.days(d(2026, 4, 30), d(2026, 5, 31))).isEqualTo(30);
    }

    @Test
    @DisplayName("February month end is not treated as day 30 (special February rule not used)")
    void februaryEnd() {
        assertThat(BOND_BASIS.days(d(2026, 2, 28), d(2026, 3, 31))).isEqualTo(33);
        assertThat(EURO.days(d(2026, 2, 28), d(2026, 3, 31))).isEqualTo(32);
        assertThat(BOND_BASIS.days(d(2026, 2, 28), d(2026, 8, 31))).isEqualTo(183);
    }

    @Test
    @DisplayName("Leap day start: 29 Feb to 31 Aug 2028")
    void leapDay() {
        assertThat(BOND_BASIS.days(d(2028, 2, 29), d(2028, 8, 31))).isEqualTo(182);
        assertThat(EURO.days(d(2028, 2, 29), d(2028, 8, 31))).isEqualTo(181);
    }

    @Test
    @DisplayName("Across a year end: 31 Dec 2026 to 31 Jan 2027 is 30 days")
    void acrossYearEnd() {
        assertThat(BOND_BASIS.days(d(2026, 12, 31), d(2027, 1, 31))).isEqualTo(30);
        assertThat(EURO.days(d(2026, 12, 31), d(2027, 1, 31))).isEqualTo(30);
    }

    @Test
    @DisplayName("One full year is exactly 1, half a year is exactly 0.5")
    void regularPeriods() {
        assertThat(BOND_BASIS.yearFraction(d(2026, 1, 15), d(2027, 1, 15), null)).isEqualByComparingTo("1");
        assertThat(EURO.yearFraction(d(2026, 3, 31), d(2026, 9, 30), null)).isEqualByComparingTo("0.5");
        assertThat(BOND_BASIS.yearFraction(d(2026, 3, 31), d(2026, 9, 30), null)).isEqualByComparingTo("0.5");
    }

    @Test
    @DisplayName("A regular period ending on 28 Feb is not exactly half a year (no February rule)")
    void februaryEndPeriodIsShort() {
        assertThat(EURO.days(d(2026, 8, 31), d(2027, 2, 28))).isEqualTo(178);
        assertThat(BOND_BASIS.days(d(2026, 8, 31), d(2027, 2, 28))).isEqualTo(178);
        assertThat(BOND_BASIS.days(d(2027, 2, 28), d(2027, 8, 31))).isEqualTo(183);
    }

    @Test
    @DisplayName("Same start and end gives 0, reversed dates are rejected")
    void zeroAndReversed() {
        assertThat(BOND_BASIS.days(d(2026, 3, 10), d(2026, 3, 10))).isZero();
        assertThatThrownBy(() -> BOND_BASIS.days(d(2026, 3, 10), d(2026, 3, 9)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EURO.yearFraction(d(2026, 3, 10), d(2026, 3, 9), null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static LocalDate d(int year, int month, int day) {
        return LocalDate.of(year, month, day);
    }
}
