package com.bondforge;

import static org.assertj.core.api.Assertions.assertThat;

import com.bondforge.config.AppProperties;
import com.bondforge.pricing.PricingEngine;
import com.bondforge.service.BatchRunService;
import com.bondforge.service.BondService;
import com.bondforge.service.CurveService;
import com.bondforge.testsupport.NoDatabase;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** Wiring and settings, without a database. The database health check is in the database tests. */
@Tag("integration")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        NoDatabase.FLYWAY_OFF, NoDatabase.NO_CONNECT_AT_STARTUP, NoDatabase.URL, NoDatabase.NO_DATABASE_HEALTH})
class BondForgeApplicationTest {

    @Autowired
    private AppProperties properties;

    @Autowired
    private TestRestTemplate http;

    @Autowired
    private PricingEngine engine;

    @Autowired
    private ApplicationContext context;

    @Test
    @DisplayName("Application starts and binds the app settings")
    void startsAndBindsSettings() {
        assertThat(properties.mode()).isEqualTo(AppProperties.Mode.SERVE);
        assertThat(properties.dataDir()).isEqualTo("data/sample");
        assertThat(properties.outputDir()).isEqualTo("output");
        assertThat(properties.pricing().threads()).isZero();
        assertThat(properties.pricing().chunkSize()).isEqualTo(256);
        assertThat(properties.pricing().maxBatchSize()).isEqualTo(50_000);
        assertThat(properties.pricing().timeout()).isEqualTo(Duration.ofSeconds(60));
    }

    @Test
    @DisplayName("The engine carries the Maven project version from the build information")
    void engineVersionFromBuild() {
        assertThat(engine.config().engineVersion()).isEqualTo("1.0.0");
        assertThat(engine.config().maxCurveAgeDays()).isEqualTo(5);
    }

    @Test
    @DisplayName("The database services are wired")
    void servicesWired() {
        assertThat(context.getBean(BondService.class)).isNotNull();
        assertThat(context.getBean(CurveService.class)).isNotNull();
        assertThat(context.getBean(BatchRunService.class)).isNotNull();
    }

    @Test
    @DisplayName("The OpenAPI page is available")
    void apiDocs() {
        assertThat(http.getForEntity("/v3/api-docs", String.class).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("Health endpoint reports UP")
    void healthEndpointIsUp() {
        ResponseEntity<String> response = http.getForEntity("/actuator/health", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).contains("\"status\":\"UP\"");
    }
}
