package com.bondforge.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.bondforge.BondForgeApplication;
import com.bondforge.batch.BatchPricingService;
import com.bondforge.testsupport.NoDatabase;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

@Tag("integration")
class PricingConfigurationTest {

    @Test
    @DisplayName("The pricing pool follows app.pricing.threads and is shut down when the application stops")
    void poolLifecycle() {
        ConfigurableApplicationContext context = SpringApplication.run(BondForgeApplication.class,
                "--server.port=0", "--app.pricing.threads=3", "--" + NoDatabase.FLYWAY_OFF,
                "--" + NoDatabase.NO_CONNECT_AT_STARTUP, "--" + NoDatabase.URL);
        ExecutorService pool = context.getBean(ExecutorService.class);

        assertThat(context.getBean(BatchPricingService.class)).isNotNull();
        assertThat(((ThreadPoolExecutor) pool).getCorePoolSize()).isEqualTo(3);
        assertThat(pool.isShutdown()).isFalse();

        context.close();

        assertThat(pool.isTerminated()).isTrue();
    }
}
