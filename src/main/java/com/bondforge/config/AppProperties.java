package com.bondforge.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Typed view of the {@code app.*} settings in {@code application.yml}.
 *
 * <p>It exists so that settings are read in one place and checked at startup. A missing or wrong
 * value stops the application before any pricing happens.
 *
 * @param mode      how the application runs
 * @param dataDir   folder with the input CSV files
 * @param outputDir folder where result files are written
 * @param persistResults whether an evaluation run is stored in the database
 * @param pricing        pricing and batch settings
 */
@Validated
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @NotNull Mode mode,
        @NotBlank String dataDir,
        @NotBlank String outputDir,
        boolean persistResults,
        @NotNull @Valid Pricing pricing) {

    /** Run mode: price the input files and exit, or serve the REST API. */
    public enum Mode {
        EVALUATE,
        SERVE
    }

    /**
     * Settings under {@code app.pricing}.
     *
     * @param threads         pricing threads; 0 means one per CPU core
     * @param chunkSize       batch items per task
     * @param queueCapacity   tasks that may wait for a thread before the caller runs them itself
     * @param maxBatchSize    largest batch accepted
     * @param timeout         time limit for one batch
     * @param minYield        lowest yield the solver searches
     * @param maxYield        highest yield the solver searches
     * @param maxCurveAgeDays oldest a curve may be, in days before settlement
     */
    public record Pricing(
            @Min(0) int threads,
            @Min(1) int chunkSize,
            @Min(1) int queueCapacity,
            @Min(1) int maxBatchSize,
            @NotNull Duration timeout,
            double minYield,
            double maxYield,
            @Min(0) int maxCurveAgeDays) {
    }
}
