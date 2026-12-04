package com.bondforge.batch;

import com.bondforge.domain.BondTerms;
import com.bondforge.domain.Quote;
import com.bondforge.domain.QuoteType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * One item of a pricing batch.
 *
 * <p>The bond is given either inline ({@code bond}) or by id ({@code bondId}, looked up in the
 * {@link MarketContext}). If both are given, the inline terms are used. Settlement is the trade
 * date plus the bond's lag, unless {@code settlementDate} is given.
 *
 * @param requestId      caller's id for this item, echoed in the result
 * @param bondId         id of a known bond, or null when {@code bond} is given
 * @param bond           inline bond terms, or null
 * @param tradeDate      trade date
 * @param settlementDate explicit settlement date, or null to derive it
 * @param type           what {@code value} is: a clean price or a yield
 * @param value          clean price per 100, or yield as a decimal
 * @param curveName      curve to compare with (curve price and z-spread), or null
 */
public record PricingRequest(String requestId, String bondId, BondTerms bond, LocalDate tradeDate,
        LocalDate settlementDate, QuoteType type, BigDecimal value, String curveName) {

    public PricingRequest {
        Objects.requireNonNull(requestId, "requestId");
        Objects.requireNonNull(tradeDate, "tradeDate");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(value, "value");
    }

    /** A request for a market quote from {@code quotes.csv}. */
    public static PricingRequest fromQuote(Quote quote) {
        return new PricingRequest(quote.quoteId(), quote.bondId(), null, quote.tradeDate(), null, quote.type(),
                quote.value(), quote.curveName());
    }
}
