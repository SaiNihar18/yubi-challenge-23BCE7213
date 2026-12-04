package com.bondforge.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Price from a stored curve. Give at most one of {@code spread} (decimal, 0.01 = 100 bps, default
 * 0) or {@code cleanPrice} (a market price, to solve its z-spread).
 */
public record CurvePriceRequest(
        @Size(max = Inputs.MAX_NAME) @Pattern(regexp = Inputs.NO_CONTROL) String bondId,
        @Valid BondDto bond,
        LocalDate tradeDate,
        LocalDate settlementDate,
        @NotBlank @Size(max = Inputs.MAX_NAME) @Pattern(regexp = Inputs.NO_CONTROL) String curveName,
        @Digits(integer = Inputs.DIGITS, fraction = Inputs.DIGITS) BigDecimal spread,
        @Digits(integer = Inputs.DIGITS, fraction = Inputs.DIGITS) BigDecimal cleanPrice) implements BondChoice {
}
