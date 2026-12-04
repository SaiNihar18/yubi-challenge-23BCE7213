package com.bondforge.service;

import static com.bondforge.domain.BondTermsBuilder.aBond;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bondforge.batch.BatchConfig;
import com.bondforge.batch.BatchPricingService;
import com.bondforge.batch.PricingExecutors;
import com.bondforge.batch.PricingRequest;
import com.bondforge.calendar.CalendarRegistry;
import com.bondforge.domain.PricingMethod;
import com.bondforge.domain.QuoteType;
import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import com.bondforge.persistence.BondRepository;
import com.bondforge.persistence.CurveRepository;
import com.bondforge.persistence.NewRun;
import com.bondforge.persistence.PricingRun;
import com.bondforge.persistence.PricingRunRepository;
import com.bondforge.persistence.StoredResult;
import com.bondforge.testsupport.Pricing;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;

/** Idempotency and row mapping logic, with mocked repositories (no database needed). */
@Tag("unit")
class BatchRunServiceTest {

    private final BondRepository bonds = mock(BondRepository.class);
    private final CurveRepository curves = mock(CurveRepository.class);
    private final PricingRunRepository runs = mock(PricingRunRepository.class);
    private final ExecutorService executor = PricingExecutors.create(2, 4);
    private BatchRunService service;

    private static final List<PricingRequest> REQUESTS = List.of(
            new PricingRequest("A", "B1", null, LocalDate.of(2026, 12, 4), null, QuoteType.YIELD,
                    new BigDecimal("0.07"), null),
            new PricingRequest("B", "NOPE", null, LocalDate.of(2026, 12, 4), null, QuoteType.CLEAN_PRICE,
                    new BigDecimal("99"), null));

    @BeforeEach
    void setUp() {
        BatchPricingService batch = new BatchPricingService(Pricing.ENGINE, executor, BatchConfig.defaults());
        service = new BatchRunService(batch, Pricing.ENGINE,
                new MarketLoader(bonds, curves, CalendarRegistry.of(List.of())), runs);
        when(bonds.findByIds(anyCollection())).thenReturn(List.of(aBond().bondId("B1").build()));
        when(curves.findByNames(anyCollection())).thenReturn(List.of());
        when(runs.findResults(anyLong())).thenReturn(List.of());
    }

    @AfterEach
    void tearDown() {
        executor.close();
    }

    private static PricingRun run(long id, String key, List<PricingRequest> requests) {
        return new PricingRun(id, key, BatchRunService.hash(requests), Instant.EPOCH, 2, 1, 1, 5, "test");
    }

    @Test
    @DisplayName("A new run saves one row per item, with prices on success and the error code on failure")
    @SuppressWarnings("unchecked")
    void savesRows() {
        when(runs.save(any(), any())).thenReturn(7L);
        when(runs.findById(7)).thenReturn(Optional.of(run(7, null, REQUESTS)));

        StoredRun stored = service.price(null, REQUESTS);

        ArgumentCaptor<NewRun> header = ArgumentCaptor.forClass(NewRun.class);
        ArgumentCaptor<List<StoredResult>> rows = ArgumentCaptor.forClass(List.class);
        verify(runs).save(header.capture(), rows.capture());
        assertThat(header.getValue().successCount()).isEqualTo(1);
        assertThat(header.getValue().errorCount()).isEqualTo(1);
        assertThat(header.getValue().engineVersion()).isEqualTo("test");
        assertThat(rows.getValue()).hasSize(2);
        assertThat(rows.getValue().get(0).dirtyPrice()).isNotNull();
        assertThat(rows.getValue().get(0).errorCode()).isNull();
        assertThat(rows.getValue().get(1).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(rows.getValue().get(1).bondId()).isEqualTo("NOPE");
        assertThat(rows.getValue().get(1).method()).isEqualTo(PricingMethod.FROM_PRICE);
        assertThat(stored.replayed()).isFalse();
    }

    @Test
    @DisplayName("A known key with the same requests returns the stored run without pricing or saving")
    void replay() {
        when(runs.findByIdempotencyKey("k")).thenReturn(Optional.of(run(3, "k", REQUESTS)));

        StoredRun stored = service.price("k", REQUESTS);

        assertThat(stored.run().runId()).isEqualTo(3);
        assertThat(stored.replayed()).isTrue();
        verify(bonds, never()).findByIds(any());
        verify(runs, never()).save(any(), any());
    }

    @Test
    @DisplayName("A key reused with different requests is refused with CONFLICT")
    void keyReuseWithOtherRequests() {
        when(runs.findByIdempotencyKey("k")).thenReturn(Optional.of(run(3, "k", REQUESTS.subList(0, 1))));

        assertThatThrownBy(() -> service.price("k", REQUESTS))
                .isInstanceOf(BondForgeException.class)
                .extracting(e -> ((BondForgeException) e).code()).isEqualTo(ErrorCode.CONFLICT);
    }

    @Test
    @DisplayName("Losing a race for a key returns the run the other request saved")
    void raceLoser() {
        when(runs.findByIdempotencyKey("k"))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(run(9, "k", REQUESTS)));
        when(runs.save(any(), any())).thenThrow(new DuplicateKeyException("duplicate key"));

        StoredRun stored = service.price("k", REQUESTS);

        assertThat(stored.run().runId()).isEqualTo(9);
        assertThat(stored.replayed()).isTrue();
    }

    @Test
    @DisplayName("Blank or too long keys and bad history limits are rejected")
    void badArguments() {
        assertThatThrownBy(() -> service.price(" ", REQUESTS)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.price("x".repeat(65), REQUESTS)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.history("B1", 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.history("B1", 1_001)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("The request hash is the same for the same requests and changes when anything changes")
    void hash() {
        assertThat(BatchRunService.hash(REQUESTS)).hasSize(64).isEqualTo(BatchRunService.hash(List.copyOf(REQUESTS)));
        assertThat(BatchRunService.hash(REQUESTS)).isNotEqualTo(BatchRunService.hash(REQUESTS.subList(0, 1)));
    }
}
