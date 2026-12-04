package com.bondforge.service;

import static com.bondforge.domain.BondTermsBuilder.aBond;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bondforge.curve.CurvePoint;
import com.bondforge.curve.YieldCurve;
import com.bondforge.domain.BondTerms;
import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import com.bondforge.persistence.BondRepository;
import com.bondforge.persistence.CurveRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Bonds and curves cannot be changed once stored (mocked repositories). */
@Tag("unit")
class ImmutableDataServiceTest {

    private final BondRepository bonds = mock(BondRepository.class);
    private final CurveRepository curves = mock(CurveRepository.class);
    private final BondService bondService = new BondService(bonds);
    private final CurveService curveService = new CurveService(curves);

    private static YieldCurve curve(double rate) {
        return new YieldCurve("C", LocalDate.of(2026, 12, 4), List.of(new CurvePoint(1, rate), new CurvePoint(5, 0.07)));
    }

    @Test
    @DisplayName("New bond is stored; the same terms again do nothing; different terms are CONFLICT")
    void bondRules() {
        BondTerms bond = aBond().build();
        when(bonds.insertIfAbsent(bond)).thenReturn(true);
        assertThat(bondService.save(bond)).isTrue();

        when(bonds.insertIfAbsent(bond)).thenReturn(false);
        when(bonds.findById(bond.bondId())).thenReturn(Optional.of(bond));
        assertThat(bondService.save(aBond().build())).isFalse();

        BondTerms changed = aBond().couponRate("0.07").build();
        assertCode(() -> bondService.save(changed), ErrorCode.CONFLICT);
    }

    @Test
    @DisplayName("Curves follow the same rule")
    void curveRules() {
        when(curves.insertIfAbsent(curve(0.06))).thenReturn(false);
        when(curves.findByNameAndDate("C", LocalDate.of(2026, 12, 4))).thenReturn(Optional.of(curve(0.06)));
        assertThat(curveService.save(curve(0.06))).isFalse();

        assertCode(() -> curveService.save(curve(0.065)), ErrorCode.CONFLICT);
    }

    @Test
    @DisplayName("Missing bonds and curves are NOT_FOUND; limits are checked")
    void notFound() {
        when(bonds.findById("X")).thenReturn(Optional.empty());
        when(curves.findLatest("X")).thenReturn(Optional.empty());

        assertCode(() -> bondService.get("X"), ErrorCode.NOT_FOUND);
        assertCode(() -> curveService.get("X", null), ErrorCode.NOT_FOUND);
        assertCode(() -> curveService.get("X", LocalDate.of(2026, 1, 1)), ErrorCode.NOT_FOUND);
        assertThatThrownBy(() -> bondService.list(0)).isInstanceOf(IllegalArgumentException.class);
    }

    private static void assertCode(ThrowingCallable call, ErrorCode code) {
        assertThatThrownBy(call).isInstanceOf(BondForgeException.class)
                .extracting(e -> ((BondForgeException) e).code()).isEqualTo(code);
    }
}
