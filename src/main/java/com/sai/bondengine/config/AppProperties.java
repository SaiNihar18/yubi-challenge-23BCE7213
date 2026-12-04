package com.sai.bondengine.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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
 */
@Validated
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @NotNull Mode mode,
        @NotBlank String dataDir,
        @NotBlank String outputDir) {

    /** Run mode: price the input files and exit, or serve the REST API. */
    public enum Mode {
        EVALUATE,
        SERVE
    }
}
