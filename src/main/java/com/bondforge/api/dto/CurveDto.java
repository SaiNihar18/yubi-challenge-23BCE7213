package com.bondforge.api.dto;

import com.bondforge.curve.CurvePoint;
import com.bondforge.curve.YieldCurve;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * A zero curve as JSON. Rates are continuously compounded decimals. The curve rules (increasing
 * tenors, rates from -5% to 50%) are checked by {@link YieldCurve} and give INVALID_CURVE.
 */
public record CurveDto(
        @NotBlank @Size(max = 32) @Pattern(regexp = Inputs.NO_CONTROL) String name,
        @NotNull LocalDate curveDate,
        @NotNull @Size(max = 1_000) List<@NotNull @Valid Point> points) {

    /** One tenor of the curve. */
    public record Point(
            @NotNull @Digits(integer = Inputs.DIGITS, fraction = Inputs.DIGITS) BigDecimal tenorYears,
            @NotNull @Digits(integer = Inputs.DIGITS, fraction = Inputs.DIGITS) BigDecimal zeroRate) {
    }

    public YieldCurve toCurve() {
        return new YieldCurve(name, curveDate, points.stream()
                .map(p -> new CurvePoint(p.tenorYears().doubleValue(), p.zeroRate().doubleValue()))
                .toList());
    }

    public static CurveDto from(YieldCurve curve) {
        return new CurveDto(curve.name(), curve.curveDate(), curve.points().stream()
                .map(p -> new Point(BigDecimal.valueOf(p.tenorYears()), BigDecimal.valueOf(p.zeroRate())))
                .toList());
    }
}
