package com.bondforge.api.dto;

import com.bondforge.demand.DemandPoint;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Observed bids for the elasticity analysis. {@code issueSize} gives a clearing price;
 * {@code predictAtPrice} a predicted quantity; a bond with a trade or settlement date adds the
 * yield view.
 */
public record DemandRequest(
        @NotNull @Size(max = 10_000) List<@NotNull @Valid Observation> observations,
        @Digits(integer = Inputs.DIGITS, fraction = Inputs.DIGITS) BigDecimal issueSize,
        @Digits(integer = Inputs.DIGITS, fraction = Inputs.DIGITS) BigDecimal predictAtPrice,
        @Size(max = Inputs.MAX_NAME) @Pattern(regexp = Inputs.NO_CONTROL) String bondId,
        @Valid BondDto bond,
        LocalDate tradeDate,
        LocalDate settlementDate) implements BondChoice {

    /** One bid: clean price per 100 and the quantity wanted at that price. */
    public record Observation(
            @NotNull @Digits(integer = Inputs.DIGITS, fraction = Inputs.DIGITS) BigDecimal price,
            @NotNull @Digits(integer = Inputs.DIGITS, fraction = Inputs.DIGITS) BigDecimal quantity) {
    }

    public List<DemandPoint> points() {
        return observations.stream().map(o -> new DemandPoint(o.price(), o.quantity())).toList();
    }

    /** True when the request names a bond, so the yield view can be added. */
    public boolean hasBond() {
        return bondId != null || bond != null;
    }

    @Override
    public String curveName() {
        return null;
    }
}
