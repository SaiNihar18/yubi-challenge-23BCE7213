package com.sai.bondengine.calendar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class CalendarTest {

    private static final LocalDate FRIDAY = LocalDate.of(2026, 12, 4);
    private static final LocalDate SATURDAY = LocalDate.of(2026, 12, 5);
    private static final LocalDate SUNDAY = LocalDate.of(2026, 12, 6);
    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 7);

    @Test
    @DisplayName("Weekend calendar: Saturday and Sunday are holidays, weekdays are business days")
    void weekendCalendar() {
        WeekendCalendar calendar = new WeekendCalendar();

        assertThat(calendar.isBusinessDay(FRIDAY)).isTrue();
        assertThat(calendar.isBusinessDay(SATURDAY)).isFalse();
        assertThat(calendar.isBusinessDay(SUNDAY)).isFalse();
        assertThat(calendar.isBusinessDay(MONDAY)).isTrue();
    }

    @Test
    @DisplayName("Holiday list calendar: listed dates and weekends are holidays")
    void holidayListCalendar() {
        HolidayListCalendar calendar = new HolidayListCalendar("IN-SAMPLE", Set.of(MONDAY));

        assertThat(calendar.isBusinessDay(FRIDAY)).isTrue();
        assertThat(calendar.isBusinessDay(SATURDAY)).isFalse();
        assertThat(calendar.isBusinessDay(MONDAY)).isFalse();
        assertThat(calendar.isBusinessDay(MONDAY.plusDays(1))).isTrue();
        assertThat(calendar.id()).isEqualTo("IN-SAMPLE");
    }

    @Test
    @DisplayName("Holiday list calendar keeps its own copy of the dates")
    void holidayListIsCopied() {
        Set<LocalDate> holidays = new HashSet<>();
        holidays.add(MONDAY);
        HolidayListCalendar calendar = new HolidayListCalendar("IN-SAMPLE", holidays);

        holidays.add(FRIDAY);

        assertThat(calendar.isBusinessDay(FRIDAY)).isTrue();
        assertThatThrownBy(() -> calendar.holidays().add(FRIDAY)).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    @DisplayName("Holiday list calendar rejects a blank id and a missing set")
    void holidayListValidation() {
        assertThatThrownBy(() -> new HolidayListCalendar(" ", Set.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new HolidayListCalendar(null, Set.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new HolidayListCalendar("X", null)).isInstanceOf(IllegalArgumentException.class);
    }
}
