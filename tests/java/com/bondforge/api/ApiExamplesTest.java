package com.bondforge.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.bondforge.api.dto.BatchRequest;
import com.bondforge.api.dto.BondDto;
import com.bondforge.api.dto.CurveDto;
import com.bondforge.api.dto.CurvePriceRequest;
import com.bondforge.testsupport.NoDatabase;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/** The whole application over real HTTP, for everything that needs no database. */
@Tag("api")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        NoDatabase.FLYWAY_OFF, NoDatabase.NO_CONNECT_AT_STARTUP, NoDatabase.URL, NoDatabase.NO_DATABASE_HEALTH})
class ApiExamplesTest {

    @Autowired
    private TestRestTemplate http;

    @Autowired
    private ObjectMapper json;

    private ResponseEntity<String> postJson(String path, String body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return http.postForEntity(path, new HttpEntity<>(body, headers), String.class);
    }

    @Test
    @DisplayName("The price example works end to end: T+1 settlement and exact dirty = clean + accrued")
    void priceExample() throws Exception {
        ResponseEntity<String> response = postJson("/api/v1/pricing/price", ApiExamples.PRICE);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        var body = json.readTree(response.getBody());
        assertThat(body.get("settlementDate").asText()).isEqualTo("2026-12-07");
        assertThat(body.get("dirtyPrice").decimalValue())
                .isEqualByComparingTo(body.get("cleanPrice").decimalValue().add(body.get("accruedInterest").decimalValue()));
        assertThat(body.get("engineVersion").asText()).isEqualTo("1.0.0");
        assertThat(response.getBody()).doesNotContainPattern("\\dE[+-]?\\d");
    }

    @Test
    @DisplayName("The yield and demand examples work end to end")
    void yieldAndDemandExamples() {
        assertThat(postJson("/api/v1/pricing/yield", ApiExamples.YIELD).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(postJson("/api/v1/demand/elasticity", ApiExamples.DEMAND).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("The examples that need a database at least parse into valid objects")
    void otherExamplesParse() throws Exception {
        assertThat(json.readValue(ApiExamples.BOND, BondDto.class).toTerms().bondId()).isEqualTo("DEMO-710-2034");
        assertThat(json.readValue(ApiExamples.CURVE, CurveDto.class).toCurve().points()).hasSize(4);
        assertThat(json.readValue(ApiExamples.BATCH, BatchRequest.class).toPricingRequests()).hasSize(2);
        assertThat(json.readValue(ApiExamples.CURVE_PRICE, CurvePriceRequest.class).toRef().curveName())
                .isEqualTo("INR-DEMO");
    }

    @Test
    @DisplayName("Swagger UI and the OpenAPI description are served, with every endpoint and the examples")
    void swagger() throws Exception {
        assertThat(http.getForEntity("/swagger-ui/index.html", String.class).getStatusCode()).isEqualTo(HttpStatus.OK);
        String docs = http.getForObject("/v3/api-docs", String.class);
        var paths = json.readTree(docs).get("paths");
        for (String path : new String[] {"/api/v1/bonds", "/api/v1/bonds/{bondId}", "/api/v1/bonds/{bondId}/cashflows",
                "/api/v1/bonds/{bondId}/pricing-history", "/api/v1/pricing/price", "/api/v1/pricing/yield",
                "/api/v1/pricing/curve", "/api/v1/pricing/batch", "/api/v1/pricing/runs/{runId}", "/api/v1/curves",
                "/api/v1/curves/{name}", "/api/v1/demand/elasticity"}) {
            assertThat(paths.has(path)).as(path).isTrue();
        }
        assertThat(docs).contains("DEMO-710-2034").contains("INR-DEMO");
    }
}
