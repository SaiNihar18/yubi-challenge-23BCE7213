package com.bondforge.domain;

import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One market quote to price: a clean price or a yield for a bond on a trade date.
 *
 * <p>Only the shape is checked here. Whether the price can be solved, or the bond exists, is
 * checked when the quote is priced, so one bad quote never stops the others.
 *
 * @param quoteId   identifier of the quote, 1 to 64 characters
 * @param bondId    the bond quoted
 * @param tradeDate trade date; settlement is worked out from the bond's lag and calendar
 * @param type      clean price or yield
 * @param value     the price per 100, or the yield as a decimal
 * @param curveName optional curve to compare with (curve price and z-spread), null when absent
 */
public record Quote(String quoteId, String bondId, LocalDate tradeDate, QuoteType type, BigDecimal value,
        String curveName) {

    public static final int MAX_QUOTE_ID_LENGTH = 64;

    public Quote {
        if (quoteId == null || quoteId.isBlank() || quoteId.length() > MAX_QUOTE_ID_LENGTH) {
            throw invalid("quote_id must be 1 to " + MAX_QUOTE_ID_LENGTH + " characters");
        }
        if (bondId == null || bondId.isBlank()) {
            throw invalid("bond_id is required");
        }
        if (tradeDate == null || type == null || value == null) {
            throw invalid("trade_date, quote_type and value are required");
        }
    }

    private static BondForgeException invalid(String message) {
        return new BondForgeException(ErrorCode.INVALID_INPUT_FILE, message);
    }
}
