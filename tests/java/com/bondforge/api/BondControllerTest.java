package com.bondforge.api;

import static com.bondforge.domain.BondTermsBuilder.aBond;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bondforge.batch.ItemPricer;
import com.bondforge.domain.BondTerms;
import com.bondforge.domain.Schedule;
import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import com.bondforge.service.BatchRunService;
import com.bondforge.service.BondService;
import com.bondforge.service.SinglePricingService;
import com.bondforge.testsupport.Pricing;
import java.time.LocalDate;
import java.util.List;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@Tag("api")
@WebMvcTest(BondController.class)
class BondControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private BondService bonds;

    @MockitoBean
    private SinglePricingService pricing;

    @MockitoBean
    private BatchRunService runs;

    private static final String MILLION_BOND = """
            {"bondId":"B1","faceValue":1000000,"couponRate":0.06,"frequency":"SEMI_ANNUAL",
             "dayCount":"THIRTY_360_BOND_BASIS","issueDate":"2026-01-15","maturityDate":"2031-01-15",
             "businessDayConvention":"FOLLOWING","calendarId":"WEEKENDS"}""";

    @Test
    @DisplayName("A new bond gives 201 with its location; amounts are printed as plain numbers")
    void create() throws Exception {
        when(bonds.save(any())).thenReturn(true);

        mvc.perform(post("/api/v1/bonds").contentType(MediaType.APPLICATION_JSON).content(MILLION_BOND))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/bonds/B1"))
                .andExpect(content().string(Matchers.containsString("\"faceValue\":1000000,")))
                .andExpect(jsonPath("$.settlementLagDays").value(1))
                .andExpect(jsonPath("$.endOfMonth").value(false));
    }

    @Test
    @DisplayName("The same bond again gives 200; different terms give 409 CONFLICT")
    void existingBond() throws Exception {
        when(bonds.save(any())).thenReturn(false);
        mvc.perform(post("/api/v1/bonds").contentType(MediaType.APPLICATION_JSON).content(MILLION_BOND))
                .andExpect(status().isOk());

        when(bonds.save(any())).thenThrow(new BondForgeException(ErrorCode.CONFLICT, "already exists"));
        mvc.perform(post("/api/v1/bonds").contentType(MediaType.APPLICATION_JSON).content(MILLION_BOND))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("CONFLICT"))
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.detail").value("already exists"))
                .andExpect(jsonPath("$.errors").isEmpty());
    }

    @Test
    @DisplayName("Missing and oversized fields give 400 with a list of field errors")
    void fieldErrors() throws Exception {
        mvc.perform(post("/api/v1/bonds").contentType(MediaType.APPLICATION_JSON)
                        .content(MILLION_BOND.replace("\"couponRate\":0.06,", "").replace("1000000", "1e999999999")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.errors[*].field").value(Matchers.containsInAnyOrder("couponRate", "faceValue")));
    }

    @Test
    @DisplayName("Unknown fields, unknown enum values and broken JSON give a clear 400")
    void unreadableBodies() throws Exception {
        mvc.perform(post("/api/v1/bonds").contentType(MediaType.APPLICATION_JSON)
                        .content(MILLION_BOND.replace("\"couponRate\"", "\"cuponRate\"")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("unknown field cuponRate"));
        mvc.perform(post("/api/v1/bonds").contentType(MediaType.APPLICATION_JSON)
                        .content(MILLION_BOND.replace("SEMI_ANNUAL", "WEEKLY")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(Matchers.startsWith("field frequency has an invalid value, allowed")));
        mvc.perform(post("/api/v1/bonds").contentType(MediaType.APPLICATION_JSON).content("{oops"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    @DisplayName("A bond rule failure (coupon 7.25) gives 400 INVALID_BOND_TERMS with the hint")
    void domainValidation() throws Exception {
        mvc.perform(post("/api/v1/bonds").contentType(MediaType.APPLICATION_JSON)
                        .content(MILLION_BOND.replace("0.06", "7.25")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_BOND_TERMS"))
                .andExpect(jsonPath("$.detail").value(Matchers.containsString("use a decimal")));
    }

    @Test
    @DisplayName("Get returns the bond or 404")
    void getBond() throws Exception {
        BondTerms bond = aBond().bondId("B1").build();
        when(bonds.get("B1")).thenReturn(bond);
        when(bonds.get("NOPE")).thenThrow(new BondForgeException(ErrorCode.NOT_FOUND, "bond NOPE not found"));

        mvc.perform(get("/api/v1/bonds/B1")).andExpect(status().isOk()).andExpect(jsonPath("$.bondId").value("B1"));
        mvc.perform(get("/api/v1/bonds/NOPE"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("List accepts a limit from 1 to 1000 and refuses others")
    void list() throws Exception {
        when(bonds.list(50)).thenReturn(List.of(aBond().build()));

        mvc.perform(get("/api/v1/bonds")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/api/v1/bonds?limit=0")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("limit"));
        mvc.perform(get("/api/v1/bonds?limit=1001")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/bonds?limit=abc")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    @DisplayName("Cash flows: full schedule without a trade date; accrued and remaining with one")
    void cashflows() throws Exception {
        Schedule schedule = Pricing.schedule(aBond().bondId("B1").faceValue("1000000").build());
        when(pricing.scheduleOf("B1")).thenReturn(schedule);
        when(pricing.prepare(any())).thenReturn(new ItemPricer.Prepared(schedule, LocalDate.of(2026, 3, 10), null));

        mvc.perform(get("/api/v1/bonds/B1/cashflows"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periods.length()").value(10))
                .andExpect(jsonPath("$.periods[0].couponPer100").value(3.0))
                .andExpect(jsonPath("$.periods[0].couponAmount").value(30000.0))
                .andExpect(jsonPath("$.accruedInterest").value(Matchers.nullValue()));
        mvc.perform(get("/api/v1/bonds/B1/cashflows?tradeDate=2026-03-09"))
                .andExpect(jsonPath("$.settlementDate").value("2026-03-10"))
                .andExpect(jsonPath("$.accruedInterest").value(0.916667))
                .andExpect(jsonPath("$.periods[0].remaining").value(true));
        mvc.perform(get("/api/v1/bonds/B1/cashflows?tradeDate=09-03-2026")).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Pricing history returns stored results")
    void history() throws Exception {
        when(runs.history("B1", 50)).thenReturn(List.of());

        mvc.perform(get("/api/v1/bonds/B1/pricing-history")).andExpect(status().isOk())
                .andExpect(content().json("[]"));
        mvc.perform(get("/api/v1/bonds/B1/pricing-history?limit=0")).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Unknown paths give 404 and wrong methods 405, both with our problem shape")
    void frameworkErrors() throws Exception {
        mvc.perform(get("/api/v1/nothing-here")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/v1/bonds/B1"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }
}
