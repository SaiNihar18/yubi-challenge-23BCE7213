package com.bondforge.persistence;

/**
 * The header values of a batch run that is about to be saved.
 *
 * @param idempotencyKey the caller's key, or null
 * @param requestHash    SHA-256 of the requests
 * @param successCount   items priced
 * @param errorCount     items with an error
 * @param durationMillis time spent pricing
 * @param engineVersion  engine that produced the numbers
 */
public record NewRun(String idempotencyKey, String requestHash, int successCount, int errorCount,
        long durationMillis, String engineVersion) {
}
