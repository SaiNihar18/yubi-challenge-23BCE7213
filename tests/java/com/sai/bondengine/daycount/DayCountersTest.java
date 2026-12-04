package com.sai.bondengine.daycount;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sai.bondengine.domain.DayCountConvention;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

@Tag("unit")
class DayCountersTest {

    @ParameterizedTest
    @EnumSource(DayCountConvention.class)
    @DisplayName("Every convention has a day counter, and the same instance is reused")
    void everyConventionHasCounter(DayCountConvention convention) {
        DayCounter counter = DayCounters.of(convention);

        assertThat(counter.convention()).isEqualTo(convention);
        assertThat(DayCounters.of(convention)).isSameAs(counter);
    }

    @Test
    @DisplayName("A null convention is rejected")
    void nullConvention() {
        assertThatThrownBy(() -> DayCounters.of(null)).isInstanceOf(NullPointerException.class);
    }
}
