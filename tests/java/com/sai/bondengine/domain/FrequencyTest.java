package com.sai.bondengine.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class FrequencyTest {

    @Test
    @DisplayName("Period length in months is 12 divided by the frequency")
    void monthsPerPeriod() {
        assertThat(Frequency.ANNUAL.monthsPerPeriod()).isEqualTo(12);
        assertThat(Frequency.SEMI_ANNUAL.monthsPerPeriod()).isEqualTo(6);
        assertThat(Frequency.QUARTERLY.monthsPerPeriod()).isEqualTo(3);
        assertThat(Frequency.MONTHLY.monthsPerPeriod()).isEqualTo(1);
        assertThat(Frequency.MONTHLY.periodsPerYear()).isEqualTo(12);
    }

    @Test
    @DisplayName("Worked example 7: month-end maturity with EOM gives month-end dates")
    void endOfMonthDates() {
        LocalDate maturity = LocalDate.of(2030, 8, 31);

        assertThat(back(maturity, 1, true)).isEqualTo("2030-02-28");
        assertThat(back(maturity, 2, true)).isEqualTo("2029-08-31");
        assertThat(back(maturity, 3, true)).isEqualTo("2029-02-28");
        assertThat(back(maturity, 4, true)).isEqualTo("2028-08-31");
        assertThat(back(maturity, 5, true)).isEqualTo("2028-02-29");
        assertThat(back(maturity, 6, true)).isEqualTo("2027-08-31");
    }

    @Test
    @DisplayName("Worked example 7: dates anchored on maturity do not drift")
    void anchoredDatesDoNotDrift() {
        LocalDate maturity = LocalDate.of(2030, 8, 30);

        assertThat(back(maturity, 1, false)).isEqualTo("2030-02-28");
        assertThat(back(maturity, 2, false)).isEqualTo("2029-08-30");
        assertThat(back(maturity, 3, false)).isEqualTo("2029-02-28");
        assertThat(back(maturity, 4, false)).isEqualTo("2028-08-30");
        assertThat(back(maturity, 5, false)).isEqualTo("2028-02-29");
    }

    @Test
    @DisplayName("EOM moves dates to month end only when the anchor is a month end")
    void endOfMonthNeedsMonthEndAnchor() {
        LocalDate februaryEnd = LocalDate.of(2030, 2, 28);

        assertThat(back(februaryEnd, 1, true)).isEqualTo("2029-08-31");
        assertThat(back(februaryEnd, 1, false)).isEqualTo("2029-08-28");
        assertThat(back(LocalDate.of(2030, 8, 15), 1, true)).isEqualTo("2030-02-15");
    }

    @Test
    @DisplayName("Zero periods back is the anchor, negative periods are rejected")
    void zeroAndNegativePeriods() {
        LocalDate anchor = LocalDate.of(2030, 8, 30);

        assertThat(back(anchor, 0, false)).isEqualTo(anchor);
        assertThatThrownBy(() -> back(anchor, -1, false)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Every frequency steps back the right number of months")
    void everyFrequency() {
        LocalDate anchor = LocalDate.of(2030, 6, 15);

        assertThat(Frequency.ANNUAL.periodsBefore(anchor, 2, false)).isEqualTo("2028-06-15");
        assertThat(Frequency.QUARTERLY.periodsBefore(anchor, 3, false)).isEqualTo("2029-09-15");
        assertThat(Frequency.MONTHLY.periodsBefore(anchor, 13, false)).isEqualTo("2029-05-15");
    }

    private static LocalDate back(LocalDate anchor, int periods, boolean endOfMonth) {
        return Frequency.SEMI_ANNUAL.periodsBefore(anchor, periods, endOfMonth);
    }
}
