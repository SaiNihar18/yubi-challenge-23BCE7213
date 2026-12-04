package com.bondforge.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Price from yield. The yield is a decimal: 0.0712 means 7.12%. */
public record PriceRequest(
        @Size(max = Inputs.MAX_NAME) @Pattern(regexp = Inputs.NO_CONTROL) String bondId,
        @Valid BondDto bond,
        LocalDate tradeDate,
        LocalDate settlementDate,
        @NotNull @Digits(integer = Inputs.DIGITS, fraction = Inputs.DIGITS) BigDecimal yield,
        @Size(max = Inputs.MAX_NAME) @Pattern(regexp = Inputs.NO_CONTROL) String curveName) implements BondChoice {
}
