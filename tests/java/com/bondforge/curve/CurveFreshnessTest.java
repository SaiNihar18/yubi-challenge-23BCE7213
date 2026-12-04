package com.bondforge.curve;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import java.time.LocalDate;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Stale and future curves (plan F12) and choosing the right curve for a settlement date. */
@Tag("unit")
class CurveFreshnessTest {

    private static final List<CurvePoint> POINTS = List.of(new CurvePoint(1, 0.06), new CurvePoint(5, 0.07));

    private static YieldCurve curve(String name, LocalDate date) {
        return new YieldCurve(name, date, POINTS);
    }

    @Test
    @DisplayName("A curve up to 5 days old is fresh; 6 days is stale")
    void ageLimit() {
        YieldCurve curve = curve("C", LocalDate.of(2026, 12, 1));

        CurveValidator.checkFresh(curve, LocalDate.of(2026, 12, 1), 5);
        CurveValidator.checkFresh(curve, LocalDate.of(2026, 12, 6), 5);
        assertStale(() -> CurveValidator.checkFresh(curve, LocalDate.of(2026, 12, 7), 5), "6 days before settlement");
    }

    @Test
    @DisplayName("A curve dated after settlement is rejected: that would be data from the future")
    void futureCurve() {
        assertStale(() -> CurveValidator.checkFresh(curve("C", LocalDate.of(2026, 12, 8)), LocalDate.of(2026, 12, 7), 5),
                "after settlement");
    }

    @Test
    @DisplayName("The curve set picks the latest curve dated on or before settlement")
    void picksLatestUsable() {
        CurveSet set = new CurveSet(List.of(
                curve("C", LocalDate.of(2026, 12, 1)),
                curve("C", LocalDate.of(2026, 12, 4)),
                curve("C", LocalDate.of(2026, 12, 9)),
                curve("OTHER", LocalDate.of(2026, 12, 6))));

        assertThat(set.forSettlement("C", LocalDate.of(2026, 12, 7)).curveDate()).isEqualTo("2026-12-04");
        assertThat(set.forSettlement("C", LocalDate.of(2026, 12, 2)).curveDate()).isEqualTo("2026-12-01");
        assertThat(set.forSettlement("C", LocalDate.of(2026, 12, 9)).curveDate()).isEqualTo("2026-12-09");
    }

    @Test
    @DisplayName("Unknown curve name is NOT_FOUND; only future curves is STALE_CURVE")
    void missingCurves() {
        CurveSet set = new CurveSet(List.of(curve("C", LocalDate.of(2026, 12, 4))));

        assertThatThrownBy(() -> set.forSettlement("NOPE", LocalDate.of(2026, 12, 7)))
                .extracting(e -> ((BondForgeException) e).code()).isEqualTo(ErrorCode.NOT_FOUND);
        assertStale(() -> set.forSettlement("C", LocalDate.of(2026, 12, 3)), "dated after settlement");
    }

    private static void assertStale(ThrowingCallable call, String messagePart) {
        assertThatThrownBy(call)
                .isInstanceOf(BondForgeException.class)
                .hasMessageContaining(messagePart)
                .extracting(e -> ((BondForgeException) e).code())
                .isEqualTo(ErrorCode.STALE_CURVE);
    }
}
