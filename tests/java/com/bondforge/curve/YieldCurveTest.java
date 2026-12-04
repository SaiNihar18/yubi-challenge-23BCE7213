package com.bondforge.curve;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class YieldCurveTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 4);
    private static final YieldCurve CURVE = new YieldCurve("TEST", DATE,
            List.of(new CurvePoint(1, 0.06), new CurvePoint(3, 0.07), new CurvePoint(10, 0.075)));

    @Test
    @DisplayName("At a tenor the curve returns that point's rate")
    void atTenors() {
        assertThat(CURVE.zeroRate(1)).isEqualTo(0.06);
        assertThat(CURVE.zeroRate(3)).isEqualTo(0.07);
        assertThat(CURVE.zeroRate(10)).isEqualTo(0.075);
    }

    @Test
    @DisplayName("Between tenors the rate is linear")
    void betweenTenors() {
        assertThat(CURVE.zeroRate(2)).isCloseTo(0.065, within(1e-15));
        assertThat(CURVE.zeroRate(1.5)).isCloseTo(0.0625, within(1e-15));
        assertThat(CURVE.zeroRate(6.5)).isCloseTo(0.0725, within(1e-15));
    }

    @Test
    @DisplayName("Outside the tenors the rate is flat")
    void outsideTenors() {
        assertThat(CURVE.zeroRate(0)).isEqualTo(0.06);
        assertThat(CURVE.zeroRate(0.25)).isEqualTo(0.06);
        assertThat(CURVE.zeroRate(30)).isEqualTo(0.075);
    }

    @Test
    @DisplayName("Discount factor is exp(-(z + spread) x t)")
    void discountFactor() {
        assertThat(CURVE.discountFactor(2, 0)).isCloseTo(StrictMath.exp(-0.065 * 2), within(1e-15));
        assertThat(CURVE.discountFactor(2, 0.01)).isCloseTo(StrictMath.exp(-0.075 * 2), within(1e-15));
        assertThat(CURVE.discountFactor(0, 0.05)).isEqualTo(1.0);
    }

    @Test
    @DisplayName("The point list is copied, so the curve cannot change later")
    void immutable() {
        List<CurvePoint> points = new ArrayList<>(List.of(new CurvePoint(1, 0.06), new CurvePoint(2, 0.07)));
        YieldCurve curve = new YieldCurve("TEST", DATE, points);

        points.add(new CurvePoint(3, 0.08));

        assertThat(curve.points()).hasSize(2);
    }

    @Test
    @DisplayName("Every shape rule rejects a bad curve with INVALID_CURVE")
    void shapeRules() {
        CurvePoint one = new CurvePoint(1, 0.06);
        CurvePoint two = new CurvePoint(2, 0.07);
        assertInvalid(() -> new YieldCurve("TEST", DATE, List.of(one)), "at least 2 points");
        assertInvalid(() -> new YieldCurve("TEST", DATE, List.of(two, one)), "strictly increasing");
        assertInvalid(() -> new YieldCurve("TEST", DATE, List.of(one, new CurvePoint(1, 0.07))), "strictly increasing");
        assertInvalid(() -> new YieldCurve("TEST", DATE, List.of(new CurvePoint(0, 0.06), two)), "greater than 0");
        assertInvalid(() -> new YieldCurve("TEST", DATE, List.of(one, new CurvePoint(2, 7.0))), "use a decimal");
        assertInvalid(() -> new YieldCurve("TEST", DATE, List.of(one, new CurvePoint(2, -0.06))), "zero rate");
        assertInvalid(() -> new YieldCurve("TEST", DATE, List.of(one, new CurvePoint(2, Double.NaN))), "zero rate");
        assertInvalid(() -> new YieldCurve(" ", DATE, List.of(one, two)), "curve name");
        assertInvalid(() -> new YieldCurve("TEST", null, List.of(one, two)), "curve date");
        assertInvalid(() -> new YieldCurve("TEST", DATE, null), "at least 2 points");
    }

    @Test
    @DisplayName("Boundary rates -0.05 and 0.50 are allowed")
    void boundaryRates() {
        new YieldCurve("TEST", DATE, List.of(new CurvePoint(1, -0.05), new CurvePoint(2, 0.50)));
    }

    private static void assertInvalid(ThrowingCallable call, String messagePart) {
        assertThatThrownBy(call)
                .isInstanceOf(BondForgeException.class)
                .hasMessageContaining(messagePart)
                .extracting(e -> ((BondForgeException) e).code())
                .isEqualTo(ErrorCode.INVALID_CURVE);
    }
}
