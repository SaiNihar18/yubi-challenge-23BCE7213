package com.bondforge.persistence;

import java.time.Instant;

/**
 * A stored batch run: the header row.
 *
 * @param runId          database id
 * @param idempotencyKey the caller's key, or null
 * @param requestHash    SHA-256 of the requests, to spot a reused key with different input
 * @param requestedAt    when it was saved
 * @param itemCount      items in the batch
 * @param successCount   items priced
 * @param errorCount     items with an error
 * @param durationMillis time spent pricing
 * @param engineVersion  engine that produced the numbers
 */
public record PricingRun(long runId, String idempotencyKey, String requestHash, Instant requestedAt, int itemCount,
        int successCount, int errorCount, long durationMillis, String engineVersion) {
}
