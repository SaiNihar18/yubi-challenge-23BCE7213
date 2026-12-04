package com.bondforge.batch;

import com.bondforge.domain.PricingResult;
import com.bondforge.error.ErrorCode;

/**
 * The outcome of one batch item: a result, or an error code and message. Never both.
 *
 * @param index        position of the item in the request list
 * @param requestId    the caller's id for the item
 * @param result       the pricing result, or null on error
 * @param errorCode    the error code, or null on success
 * @param errorMessage what went wrong, or null on success
 */
public record BatchItemResult(int index, String requestId, PricingResult result, ErrorCode errorCode,
        String errorMessage) {

    public static BatchItemResult success(int index, String requestId, PricingResult result) {
        return new BatchItemResult(index, requestId, result, null, null);
    }

    public static BatchItemResult failure(int index, String requestId, ErrorCode code, String message) {
        return new BatchItemResult(index, requestId, null, code, message);
    }

    public boolean isSuccess() {
        return result != null;
    }
}
