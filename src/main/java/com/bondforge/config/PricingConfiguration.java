package com.bondforge.config;

import com.bondforge.batch.BatchConfig;
import com.bondforge.batch.BatchPricingService;
import com.bondforge.batch.PricingExecutors;
import com.bondforge.pricing.PricingConfig;
import com.bondforge.pricing.PricingEngine;
import java.util.concurrent.ExecutorService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Creates the pricing objects once, from {@code app.pricing} settings.
 *
 * <p>The core classes know nothing about Spring; this class is the only place that connects them.
 * The thread pool is closed when the application stops ({@code ExecutorService.close()} lets
 * running tasks finish, then stops the threads).
 */
@Configuration
public class PricingConfiguration {

    /** Version used when the build information file is absent, for example inside an IDE. */
    static final String UNKNOWN_VERSION = "dev";

    @Bean
    public PricingEngine pricingEngine(AppProperties properties, ObjectProvider<BuildProperties> build) {
        AppProperties.Pricing pricing = properties.pricing();
        BuildProperties buildProperties = build.getIfAvailable();
        String version = buildProperties == null ? UNKNOWN_VERSION : buildProperties.getVersion();
        return new PricingEngine(new PricingConfig(pricing.minYield(), pricing.maxYield(),
                pricing.maxCurveAgeDays(), version));
    }

    @Bean(destroyMethod = "close")
    public ExecutorService pricingExecutor(AppProperties properties) {
        return PricingExecutors.create(properties.pricing().threads(), properties.pricing().queueCapacity());
    }

    @Bean
    public BatchPricingService batchPricingService(PricingEngine engine, ExecutorService pricingExecutor,
            AppProperties properties) {
        AppProperties.Pricing pricing = properties.pricing();
        return new BatchPricingService(engine, pricingExecutor,
                new BatchConfig(pricing.chunkSize(), pricing.maxBatchSize(), pricing.timeout()));
    }
}
