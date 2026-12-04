package com.bondforge.api;

import static com.bondforge.domain.BondTermsBuilder.aBond;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bondforge.batch.ItemPricer;
import com.bondforge.curve.CurvePoint;
import com.bondforge.curve.YieldCurve;
import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import com.bondforge.pricing.PricingConfig;
import com.bondforge.pricing.PricingEngine;
import com.bondforge.service.CurveService;
import com.bondforge.service.SinglePricingService;
import com.bondforge.testsupport.Pricing;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@Tag("api")
@WebMvcTest({CurveController.class, DemandController.class})
@Import(CurveAndDemandControllerTest.RealEngine.class)
class CurveAndDemandControllerTest {

    /** The demand math is pure computation, so the real engine is used. */
    @TestConfiguration
    static class RealEngine {
        @Bean
        PricingEngine pricingEngine() {
            return new PricingEngine(PricingConfig.withDefaults("test"));
        }
    }

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CurveService curves;

    @MockitoBean
    private SinglePricingService pricing;

    @Test
    @DisplayName("Curves: 201 new, 200 same again, 409 different, 422 broken")
    void createCurve() throws Exception {
        when(curves.save(any())).thenReturn(true).thenReturn(false)
                .thenThrow(new BondForgeException(ErrorCode.CONFLICT, "differs"));

        mvc.perform(json("/api/v1/curves", ApiExamples.CURVE)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.points.length()").value(4));
        mvc.perform(json("/api/v1/curves", ApiExamples.CURVE)).andExpect(status().isOk());
        mvc.perform(json("/api/v1/curves", ApiExamples.CURVE)).andExpect(status().isConflict());
        mvc.perform(json("/api/v1/curves", ApiExamples.CURVE.replace("\"tenorYears\": 2,", "\"tenorYears\": 0.5,")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INVALID_CURVE"));
        mvc.perform(json("/api/v1/curves", "{\"name\":\"C\",\"curveDate\":\"2026-12-04\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("points"));
    }

    @Test
    @DisplayName("Curves: get latest or by date, 404 when missing")
    void getCurve() throws Exception {
        YieldCurve curve = new YieldCurve("C", LocalDate.of(2026, 12, 4),
                List.of(new CurvePoint(1, 0.065), new CurvePoint(5, 0.07)));
        when(curves.get("C", null)).thenReturn(curve);
        when(curves.get("C", LocalDate.of(2026, 1, 1)))
                .thenThrow(new BondForgeException(ErrorCode.NOT_FOUND, "curve C dated 2026-01-01 not found"));

        mvc.perform(get("/api/v1/curves/C")).andExpect(status().isOk())
                .andExpect(jsonPath("$.points[0].zeroRate").value(0.065));
        mvc.perform(get("/api/v1/curves/C?date=2026-01-01")).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Demand: elasticity, clearing price and predicted quantity from the example")
    void demand() throws Exception {
        mvc.perform(json("/api/v1/demand/elasticity",
                        ApiExamples.DEMAND.replace("\"issueSize\": 5000", "\"issueSize\": 5000, \"predictAtPrice\": 100")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.observations").value(5))
                .andExpect(jsonPath("$.classification").value("ELASTIC"))
                .andExpect(jsonPath("$.clearingPrice").isNumber())
                .andExpect(jsonPath("$.predictedQuantity").isNumber())
                .andExpect(jsonPath("$.yieldView").doesNotExist() /* null */);
    }

    @Test
    @DisplayName("Demand with a bond adds the yield view")
    void demandYieldView() throws Exception {
        when(pricing.prepare(any())).thenReturn(new ItemPricer.Prepared(
                Pricing.schedule(aBond().build()), LocalDate.of(2026, 12, 7), null));

        mvc.perform(json("/api/v1/demand/elasticity", ApiExamples.DEMAND.replace("\"issueSize\": 5000",
                        "\"issueSize\": 5000, \"bondId\": \"B1\", \"tradeDate\": \"2026-12-04\"")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.yieldView.length()").value(5))
                .andExpect(jsonPath("$.yieldView[0].yield").isNumber());
    }

    @Test
    @DisplayName("Demand data that cannot be fitted gives 400 INVALID_DEMAND_DATA")
    void demandErrors() throws Exception {
        String twoPoints = "{\"observations\":[{\"price\":99,\"quantity\":5},{\"price\":100,\"quantity\":4}]}";
        mvc.perform(json("/api/v1/demand/elasticity", twoPoints)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_DEMAND_DATA"));
        mvc.perform(json("/api/v1/demand/elasticity", twoPoints.replace("\"quantity\":5", "\"quantity\":-5")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_DEMAND_DATA"));
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder json(
            String path, String body) {
        return post(path).contentType(MediaType.APPLICATION_JSON).content(body);
    }
}
