package com.bondforge.numeric;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class RoundingTest {

    @Test
    @DisplayName("Half-even rounding: a tie goes to the even digit")
    void halfEven() {
        assertThat(Rounding.price(new BigDecimal("1.0000005"))).isEqualByComparingTo("1.000000");
        assertThat(Rounding.price(new BigDecimal("1.0000015"))).isEqualByComparingTo("1.000002");
        assertThat(Rounding.price(new BigDecimal("1.00000051"))).isEqualByComparingTo("1.000001");
    }

    @Test
    @DisplayName("Each output kind has its own number of decimals")
    void scales() {
        assertThat(Rounding.price(95.0262960518).scale()).isEqualTo(6);
        assertThat(Rounding.yield(0.071234567891).toPlainString()).isEqualTo("0.07123457");
        assertThat(Rounding.risk(2.77735611).toPlainString()).isEqualTo("2.777356");
        assertThat(Rounding.dv01(0.0239930412345).toPlainString()).isEqualTo("0.02399304");
        assertThat(Rounding.spreadBps(123.456789).toPlainString()).isEqualTo("123.4568");
    }

    @Test
    @DisplayName("Negative zero is printed as zero")
    void negativeZero() {
        assertThat(Rounding.risk(-0.0).toPlainString()).isEqualTo("0.000000");
    }

    @Test
    @DisplayName("NaN and infinity are refused, never printed")
    void notFinite() {
        assertThatThrownBy(() -> Rounding.price(Double.NaN)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> Rounding.yield(Double.POSITIVE_INFINITY)).isInstanceOf(IllegalStateException.class);
    }
}
