package com.sai.bondengine;

import static org.assertj.core.api.Assertions.assertThat;

import com.sai.bondengine.config.AppProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

@Tag("integration")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class BondEngineApplicationTest {

    @Autowired
    private AppProperties properties;

    @Autowired
    private TestRestTemplate http;

    @Test
    @DisplayName("Application starts and binds the app settings")
    void startsAndBindsSettings() {
        assertThat(properties.mode()).isEqualTo(AppProperties.Mode.SERVE);
        assertThat(properties.dataDir()).isEqualTo("data/sample");
        assertThat(properties.outputDir()).isEqualTo("output");
    }

    @Test
    @DisplayName("Health endpoint reports UP")
    void healthEndpointIsUp() {
        ResponseEntity<String> response = http.getForEntity("/actuator/health", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).contains("\"status\":\"UP\"");
    }
}
