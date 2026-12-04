package com.sai.bondengine.calendar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.api.Test;

@Tag("unit")
class BusinessDayConventionTest {

    private static final HolidayCalendar WEEKENDS = new WeekendCalendar();

    @Test
    @DisplayName("Worked example 8: Saturday 31 Jan 2026 under each convention")
    void saturdayMonthEnd() {
        LocalDate saturday = LocalDate.of(2026, 1, 31);

        assertThat(BusinessDayConvention.UNADJUSTED.adjust(saturday, WEEKENDS)).isEqualTo("2026-01-31");
        assertThat(BusinessDayConvention.FOLLOWING.adjust(saturday, WEEKENDS)).isEqualTo("2026-02-02");
        assertThat(BusinessDayConvention.MODIFIED_FOLLOWING.adjust(saturday, WEEKENDS)).isEqualTo("2026-01-30");
        assertThat(BusinessDayConvention.PRECEDING.adjust(saturday, WEEKENDS)).isEqualTo("2026-01-30");
    }

    @ParameterizedTest
    @EnumSource(BusinessDayConvention.class)
    @DisplayName("A business day is never moved")
    void businessDayUnchanged(BusinessDayConvention convention) {
        LocalDate wednesday = LocalDate.of(2026, 3, 11);

        assertThat(convention.adjust(wednesday, WEEKENDS)).isEqualTo(wednesday);
    }

    @Test
    @DisplayName("Modified following stays in the month when it can")
    void modifiedFollowingStaysWhenSameMonth() {
        LocalDate saturday = LocalDate.of(2026, 3, 14);

        assertThat(BusinessDayConvention.MODIFIED_FOLLOWING.adjust(saturday, WEEKENDS)).isEqualTo("2026-03-16");
    }

    @Test
    @DisplayName("Modified following moves back at a year end")
    void modifiedFollowingAtYearEnd() {
        LocalDate sunday = LocalDate.of(2027, 1, 31);
        HolidayCalendar newYear = new HolidayListCalendar("TEST", Set.of(LocalDate.of(2027, 12, 31)));

        assertThat(BusinessDayConvention.MODIFIED_FOLLOWING.adjust(sunday, WEEKENDS)).isEqualTo("2027-01-29");
        assertThat(BusinessDayConvention.MODIFIED_FOLLOWING.adjust(LocalDate.of(2027, 12, 31), newYear))
                .isEqualTo("2027-12-30");
    }

    @Test
    @DisplayName("Holidays are skipped as well as weekends")
    void holidaysSkipped() {
        HolidayCalendar calendar = new HolidayListCalendar("TEST", Set.of(LocalDate.of(2026, 2, 2)));
        LocalDate saturday = LocalDate.of(2026, 1, 31);

        assertThat(BusinessDayConvention.FOLLOWING.adjust(saturday, calendar)).isEqualTo("2026-02-03");
        assertThat(BusinessDayConvention.PRECEDING.adjust(LocalDate.of(2026, 2, 2), calendar))
                .isEqualTo("2026-01-30");
    }

    @Test
    @DisplayName("A calendar with no business days gives a clear error instead of looping forever")
    void noBusinessDays() {
        HolidayCalendar never = date -> false;

        assertThatThrownBy(() -> BusinessDayConvention.FOLLOWING.adjust(LocalDate.of(2026, 1, 1), never))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("No business day");
    }
}
