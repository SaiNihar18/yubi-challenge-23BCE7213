package com.bondforge.persistence;

import com.bondforge.domain.PricingMethod;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * One stored batch item. A successful item has prices; a failed one has an error code and message.
 * Curve columns are null when no curve was used.
 *
 * <p>When saving, {@code runId} and {@code createdAt} are ignored: the database sets them.
 */
public record StoredResult(
        long runId,
        int itemIndex,
        String requestId,
        String bondId,
        LocalDate settlementDate,
        PricingMethod method,
        String curveName,
        LocalDate curveDate,
        BigDecimal cleanPrice,
        BigDecimal accruedInterest,
        BigDecimal dirtyPrice,
        BigDecimal yield,
        BigDecimal macaulayDuration,
        BigDecimal modifiedDuration,
        BigDecimal convexity,
        BigDecimal dv01,
        BigDecimal yieldElasticity,
        BigDecimal curveDirtyPrice,
        BigDecimal zSpreadBps,
        String errorCode,
        String errorMessage,
        Instant createdAt) {
}
