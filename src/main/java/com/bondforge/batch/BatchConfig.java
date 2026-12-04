package com.bondforge.batch;

import java.time.Duration;
import java.util.Objects;

/**
 * Limits and tuning of batch pricing.
 *
 * @param chunkSize    items per task; bigger chunks mean less task overhead, smaller chunks spread
 *                     work more evenly across threads
 * @param maxBatchSize largest batch accepted; larger ones are refused with BATCH_TOO_LARGE
 * @param timeout      time limit for the whole batch; unfinished items get BATCH_TIMED_OUT
 */
public record BatchConfig(int chunkSize, int maxBatchSize, Duration timeout) {

    public static final int DEFAULT_CHUNK_SIZE = 256;
    public static final int DEFAULT_MAX_BATCH_SIZE = 50_000;
    public static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(60);

    public BatchConfig {
        Objects.requireNonNull(timeout, "timeout");
        if (chunkSize < 1 || maxBatchSize < 1 || timeout.isNegative() || timeout.isZero()) {
            throw new IllegalArgumentException("chunkSize, maxBatchSize and timeout must be positive");
        }
    }

    public static BatchConfig defaults() {
        return new BatchConfig(DEFAULT_CHUNK_SIZE, DEFAULT_MAX_BATCH_SIZE, DEFAULT_TIMEOUT);
    }
}
