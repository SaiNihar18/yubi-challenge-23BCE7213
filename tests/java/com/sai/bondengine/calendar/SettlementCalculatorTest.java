package com.sai.bondengine.calendar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class SettlementCalculatorTest {

    private static final HolidayCalendar WEEKENDS = new WeekendCalendar();
    private static final LocalDate THURSDAY = LocalDate.of(2026, 12, 3);
    private static final LocalDate FRIDAY = LocalDate.of(2026, 12, 4);
    private static final LocalDate SATURDAY = LocalDate.of(2026, 12, 5);
    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 7);

    @Test
    @DisplayName("Worked example 9: T+1 from Friday 4 Dec 2026 settles Monday 7 Dec 2026")
    void tPlusOneOverWeekend() {
        assertThat(SettlementCalculator.addBusinessDays(FRIDAY, 1, WEEKENDS)).isEqualTo(MONDAY);
    }

    @Test
    @DisplayName("T+1 skips a holiday on the next business day")
    void tPlusOneOverHoliday() {
        HolidayCalendar calendar = new HolidayListCalendar("TEST", Set.of(MONDAY));

        assertThat(SettlementCalculator.addBusinessDays(FRIDAY, 1, calendar)).isEqualTo("2026-12-08");
    }

    @Test
    @DisplayName("T+2 from Thursday counts Friday and Monday")
    void tPlusTwo() {
        assertThat(SettlementCalculator.addBusinessDays(THURSDAY, 2, WEEKENDS)).isEqualTo(MONDAY);
    }

    @Test
    @DisplayName("T+0 keeps a business day and rolls a weekend forward")
    void tPlusZero() {
        assertThat(SettlementCalculator.addBusinessDays(FRIDAY, 0, WEEKENDS)).isEqualTo(FRIDAY);
        assertThat(SettlementCalculator.addBusinessDays(SATURDAY, 0, WEEKENDS)).isEqualTo(MONDAY);
    }

    @Test
    @DisplayName("T+1 from a Saturday settles on Monday, the first business day after it")
    void tPlusOneFromWeekend() {
        assertThat(SettlementCalculator.addBusinessDays(SATURDAY, 1, WEEKENDS)).isEqualTo(MONDAY);
    }

    @Test
    @DisplayName("A negative lag is rejected")
    void negativeLag() {
        assertThatThrownBy(() -> SettlementCalculator.addBusinessDays(FRIDAY, -1, WEEKENDS))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
