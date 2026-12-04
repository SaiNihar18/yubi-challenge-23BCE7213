package com.bondforge.api.dto;

import com.bondforge.batch.PricingRequest;
import com.bondforge.domain.QuoteType;
import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import com.bondforge.service.BondRef;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/** One item of a batch: exactly one of {@code yield} or {@code cleanPrice}. */
public record BatchItemRequest(
        @Size(max = Inputs.MAX_NAME) @Pattern(regexp = Inputs.NO_CONTROL) String requestId,
        @Size(max = Inputs.MAX_NAME) @Pattern(regexp = Inputs.NO_CONTROL) String bondId,
        @Valid BondDto bond,
        LocalDate tradeDate,
        LocalDate settlementDate,
        @Digits(integer = Inputs.DIGITS, fraction = Inputs.DIGITS) BigDecimal yield,
        @Digits(integer = Inputs.DIGITS, fraction = Inputs.DIGITS) BigDecimal cleanPrice,
        @Size(max = Inputs.MAX_NAME) @Pattern(regexp = Inputs.NO_CONTROL) String curveName) implements BondChoice {

    /** @param index position in the batch, used in messages and for the default request id */
    public PricingRequest toPricingRequest(int index) {
        BondRef ref;
        try {
            ref = toRef();
            if ((yield == null) == (cleanPrice == null)) {
                throw new BondForgeException(ErrorCode.INVALID_REQUEST, "give exactly one of yield or cleanPrice");
            }
        } catch (BondForgeException e) {
            throw new BondForgeException(e.code(), "item " + index + ": " + e.getMessage());
        }
        QuoteType type = yield != null ? QuoteType.YIELD : QuoteType.CLEAN_PRICE;
        LocalDate trade = ref.tradeDate() != null ? ref.tradeDate() : ref.settlementDate();
        return new PricingRequest(requestId != null ? requestId : "item-" + index, ref.bondId(), ref.bond(), trade,
                ref.settlementDate(), type, yield != null ? yield : cleanPrice, curveName);
    }
}
