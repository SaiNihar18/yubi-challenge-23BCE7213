package com.bondforge.evaluation;

import com.bondforge.batch.BatchItemResult;
import com.bondforge.domain.Quote;

/**
 * A quote and what happened to it.
 *
 * @param quote           the input quote
 * @param item            the pricing result or error
 * @param invariantFailed true if the result broke a self check
 */
public record QuoteOutcome(Quote quote, BatchItemResult item, boolean invariantFailed) {

    /** OK, ERROR or INVARIANT_FAILED. */
    public String status() {
        if (!item.isSuccess()) {
            return "ERROR";
        }
        return invariantFailed ? "INVARIANT_FAILED" : "OK";
    }
}
