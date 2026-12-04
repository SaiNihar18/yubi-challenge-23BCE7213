package com.bondforge.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Yield from a clean price per 100 face. */
public record YieldRequest(
        @Size(max = Inputs.MAX_NAME) @Pattern(regexp = Inputs.NO_CONTROL) String bondId,
        @Valid BondDto bond,
        LocalDate tradeDate,
        LocalDate settlementDate,
        @NotNull @Digits(integer = Inputs.DIGITS, fraction = Inputs.DIGITS) BigDecimal cleanPrice,
        @Size(max = Inputs.MAX_NAME) @Pattern(regexp = Inputs.NO_CONTROL) String curveName) implements BondChoice {
}
