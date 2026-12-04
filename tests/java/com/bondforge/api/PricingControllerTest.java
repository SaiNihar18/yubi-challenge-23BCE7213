package com.bondforge.api;

import static com.bondforge.domain.BondTermsBuilder.aBond;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bondforge.domain.PricingResult;
import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import com.bondforge.persistence.PricingRun;
import com.bondforge.service.BatchRunService;
import com.bondforge.service.SinglePricingService;
import com.bondforge.service.StoredRun;
import com.bondforge.testsupport.Pricing;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@Tag("api")
@WebMvcTest(PricingController.class)
class PricingControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private SinglePricingService pricing;

    @MockitoBean
    private BatchRunService runs;

    private static final PricingResult RESULT = Pricing.ENGINE.priceFromYield(
            Pricing.schedule(aBond().bondId("B1").build()), LocalDate.of(2026, 3, 10), 0.065);

    private static final String PRICE = "{\"bondId\":\"B1\",\"tradeDate\":\"2026-03-09\",\"yield\":0.065}";
    private static final StoredRun RUN = new StoredRun(
            new PricingRun(5, "k", "h", Instant.EPOCH, 0, 0, 0, 1, "1.0.0"), List.of(), false);

    private ResultActions postJson(String path, String body) throws Exception {
        return mvc.perform(post("/api/v1/pricing" + path).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private void expectError(ResultActions actions, int httpStatus, ErrorCode code) throws Exception {
        actions.andExpect(status().is(httpStatus))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value(code.name()));
    }

    @Test
    @DisplayName("Price from yield returns every result field, with plain decimal numbers")
    void price() throws Exception {
        when(pricing.fromYield(any(), anyDouble())).thenReturn(RESULT);

        postJson("/price", PRICE).andExpect(status().isOk())
                .andExpect(jsonPath("$.bondId").value("B1"))
                .andExpect(jsonPath("$.settlementDate").value("2026-03-10"))
                .andExpect(jsonPath("$.cleanPrice").exists())
                .andExpect(jsonPath("$.dv01").exists())
                .andExpect(jsonPath("$.yieldElasticity").exists())
                .andExpect(jsonPath("$.engineVersion").value("test"))
                .andExpect(content().string(Matchers.not(Matchers.matchesPattern(".*\\dE[+-]?\\d.*"))));
    }

    @Test
    @DisplayName("Exactly one of bondId or bond, and of tradeDate or settlementDate")
    void exactlyOne() throws Exception {
        String bond = "{\"bondId\":\"X\",\"faceValue\":100,\"couponRate\":0.05,\"frequency\":\"ANNUAL\","
                + "\"dayCount\":\"ACT_360\",\"issueDate\":\"2026-01-01\",\"maturityDate\":\"2027-01-01\","
                + "\"businessDayConvention\":\"FOLLOWING\",\"calendarId\":\"WEEKENDS\"}";
        expectError(postJson("/price", PRICE.replace("\"bondId\":\"B1\",", "")), 400, ErrorCode.INVALID_REQUEST);
        expectError(postJson("/price", PRICE.replace("{\"bondId\":\"B1\",", "{\"bondId\":\"B1\",\"bond\":" + bond + ",")),
                400, ErrorCode.INVALID_REQUEST);
        expectError(postJson("/price", PRICE.replace("\"tradeDate\":\"2026-03-09\",", "")), 400, ErrorCode.INVALID_REQUEST);
        expectError(postJson("/price", PRICE.replace("}", ",\"settlementDate\":\"2026-03-10\"}")), 400,
                ErrorCode.INVALID_REQUEST);
        postJson("/price", PRICE.replace(",\"yield\":0.065", "")).andExpect(jsonPath("$.errors[0].field").value("yield"));
    }

    @Test
    @DisplayName("Yield from price: an impossible price is 422 YIELD_OUT_OF_RANGE, a non-converging solve 422")
    void yieldErrors() throws Exception {
        String body = "{\"bondId\":\"B1\",\"tradeDate\":\"2026-03-09\",\"cleanPrice\":100000}";
        when(pricing.fromCleanPrice(any(), any()))
                .thenThrow(new BondForgeException(ErrorCode.YIELD_OUT_OF_RANGE, "too high"))
                .thenThrow(new BondForgeException(ErrorCode.SOLVER_DID_NOT_CONVERGE, "stuck"));

        expectError(postJson("/yield", body), 422, ErrorCode.YIELD_OUT_OF_RANGE);
        expectError(postJson("/yield", body), 422, ErrorCode.SOLVER_DID_NOT_CONVERGE);
    }

    @Test
    @DisplayName("Curve pricing: spread or market price, not both; stale and missing curves give 422 and 404")
    void curve() throws Exception {
        String body = "{\"bondId\":\"B1\",\"tradeDate\":\"2026-03-09\",\"curveName\":\"C\"}";
        when(pricing.fromCurve(any(), anyDouble())).thenReturn(RESULT);
        when(pricing.fromCleanPrice(any(), any())).thenReturn(RESULT);

        postJson("/curve", body).andExpect(status().isOk());
        verify(pricing).fromCurve(any(), eq(0.0));
        postJson("/curve", body.replace("}", ",\"cleanPrice\":99.5}")).andExpect(status().isOk());
        expectError(postJson("/curve", body.replace("}", ",\"cleanPrice\":99.5,\"spread\":0.01}")), 400,
                ErrorCode.INVALID_REQUEST);
        expectError(postJson("/curve", body.replace(",\"curveName\":\"C\"", "")), 400, ErrorCode.INVALID_REQUEST);

        when(pricing.fromCurve(any(), anyDouble()))
                .thenThrow(new BondForgeException(ErrorCode.STALE_CURVE, "old"))
                .thenThrow(new BondForgeException(ErrorCode.INVALID_CURVE, "bad"))
                .thenThrow(new BondForgeException(ErrorCode.NOT_FOUND, "curve C not found"));
        expectError(postJson("/curve", body), 422, ErrorCode.STALE_CURVE);
        expectError(postJson("/curve", body), 422, ErrorCode.INVALID_CURVE);
        expectError(postJson("/curve", body), 404, ErrorCode.NOT_FOUND);
    }

    @Test
    @DisplayName("Batch: passes the idempotency key and converts items in order")
    @SuppressWarnings("unchecked")
    void batch() throws Exception {
        when(runs.price(any(), any())).thenReturn(RUN);

        mvc.perform(post("/api/v1/pricing/batch").header("Idempotency-Key", "k-1")
                        .contentType(MediaType.APPLICATION_JSON).content(ApiExamples.BATCH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.run.runId").value(5))
                .andExpect(jsonPath("$.replayed").value(false));

        ArgumentCaptor<List<com.bondforge.batch.PricingRequest>> requests = ArgumentCaptor.forClass(List.class);
        verify(runs).price(eq("k-1"), requests.capture());
        org.assertj.core.api.Assertions.assertThat(requests.getValue())
                .extracting(com.bondforge.batch.PricingRequest::requestId).containsExactly("A", "B");
        postJson("/batch", "{\"items\":[]}").andExpect(status().isOk());
        verify(runs).price(isNull(), eq(List.of()));
    }

    @Test
    @DisplayName("Batch errors: bad key, bad item, too large (400) and key reuse (409)")
    void batchErrors() throws Exception {
        for (String key : new String[] {" ", "x".repeat(65)}) {
            expectError(mvc.perform(post("/api/v1/pricing/batch").header("Idempotency-Key", key)
                    .contentType(MediaType.APPLICATION_JSON).content(ApiExamples.BATCH)), 400, ErrorCode.INVALID_REQUEST);
        }
        expectError(postJson("/batch", "{}"), 400, ErrorCode.INVALID_REQUEST);
        expectError(postJson("/batch", "{\"items\":[null]}"), 400, ErrorCode.INVALID_REQUEST);
        postJson("/batch", "{\"items\":[{\"bondId\":\"B1\",\"tradeDate\":\"2026-03-09\",\"yield\":0.05,\"cleanPrice\":99}]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("item 0: give exactly one of yield or cleanPrice"));

        when(runs.price(any(), any()))
                .thenThrow(new BondForgeException(ErrorCode.BATCH_TOO_LARGE, "too big"))
                .thenThrow(new BondForgeException(ErrorCode.CONFLICT, "key reused"));
        expectError(postJson("/batch", ApiExamples.BATCH), 400, ErrorCode.BATCH_TOO_LARGE);
        expectError(postJson("/batch", ApiExamples.BATCH), 409, ErrorCode.CONFLICT);
    }

    @Test
    @DisplayName("Get a run: 200, 404, and a non-numeric id is 400")
    void getRun() throws Exception {
        when(runs.get(5)).thenReturn(RUN);
        when(runs.get(6)).thenThrow(new BondForgeException(ErrorCode.NOT_FOUND, "pricing run 6 not found"));

        mvc.perform(get("/api/v1/pricing/runs/5")).andExpect(status().isOk());
        expectError(mvc.perform(get("/api/v1/pricing/runs/6")), 404, ErrorCode.NOT_FOUND);
        expectError(mvc.perform(get("/api/v1/pricing/runs/abc")), 400, ErrorCode.INVALID_REQUEST);
    }

    @Test
    @DisplayName("Database down is 503 and an unexpected bug is 500, with no internal details")
    void serverErrors() throws Exception {
        when(runs.get(anyLong()))
                .thenThrow(new DataAccessResourceFailureException("connection refused to 10.0.0.1"))
                .thenThrow(new IllegalStateException("secret internal detail"));

        mvc.perform(get("/api/v1/pricing/runs/1")).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("DATABASE_UNAVAILABLE"))
                .andExpect(content().string(Matchers.not(Matchers.containsString("10.0.0.1"))));
        mvc.perform(get("/api/v1/pricing/runs/1")).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(content().string(Matchers.not(Matchers.containsString("secret"))));
    }
}
