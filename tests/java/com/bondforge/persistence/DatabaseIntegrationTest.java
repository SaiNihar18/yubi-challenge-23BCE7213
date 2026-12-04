package com.bondforge.persistence;

import static com.bondforge.domain.BondTermsBuilder.aBond;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bondforge.BondForgeApplication;
import com.bondforge.batch.PricingRequest;
import com.bondforge.curve.YieldCurve;
import com.bondforge.domain.BondTerms;
import com.bondforge.domain.Frequency;
import com.bondforge.domain.Quote;
import com.bondforge.domain.QuoteType;
import com.bondforge.evaluation.Evaluation;
import com.bondforge.evaluation.EvaluationReport;
import com.bondforge.evaluation.EvaluationStore;
import com.bondforge.evaluation.InputData;
import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import com.bondforge.marketdata.BondLoader;
import com.bondforge.marketdata.CurveLoader;
import com.bondforge.marketdata.QuoteLoader;
import com.bondforge.service.BatchRunService;
import com.bondforge.service.BondService;
import com.bondforge.service.CurveService;
import com.bondforge.service.StoredRun;
import com.bondforge.testsupport.TestDatabase;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Everything that depends on real PostgreSQL behaviour. Skipped when no database is available. */
@Tag("integration")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@EnabledIf("com.bondforge.testsupport.TestDatabase#isAvailable")
class DatabaseIntegrationTest {

    private static final List<BondTerms> SAMPLE_BONDS = BondLoader.load(Path.of("data", "sample", "bonds.csv")).items();
    private static final YieldCurve SAMPLE_CURVE =
            CurveLoader.load(Path.of("data", "sample", "curves.csv")).items().get(0);

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        TestDatabase.register(registry);
    }

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private TestRestTemplate http;

    @Autowired
    private BondService bonds;

    @Autowired
    private CurveService curves;

    @Autowired
    private BatchRunService batchRuns;

    @Autowired
    private PricingRunRepository runRepository;

    @Autowired
    private Evaluation evaluation;

    @Autowired
    private EvaluationStore evaluationStore;

    @BeforeEach
    void emptyTables() {
        jdbc.sql("TRUNCATE pricing_result, pricing_run, curve_point, yield_curve, bond RESTART IDENTITY CASCADE")
                .update();
    }

    private List<PricingRequest> sampleRequests() {
        SAMPLE_BONDS.forEach(bonds::save);
        curves.save(SAMPLE_CURVE);
        return QuoteLoader.load(Path.of("data", "sample", "quotes.csv")).items().stream()
                .map((Quote quote) -> PricingRequest.fromQuote(quote))
                .toList();
    }

    private long count(String table) {
        return jdbc.sql("SELECT count(*) FROM " + table).query(Long.class).single();
    }

    @Test
    @DisplayName("With a real database, the health endpoint reports UP")
    void healthWithDatabase() {
        assertThat(http.getForEntity("/actuator/health", String.class).getBody()).contains("\"status\":\"UP\"");
    }

    @Test
    @DisplayName("Flyway creates the tables and the history index")
    void migrations() {
        assertThat(jdbc.sql("SELECT count(*) FROM flyway_schema_history WHERE success").query(Long.class).single())
                .isGreaterThanOrEqualTo(1);
        assertThat(jdbc.sql("SELECT indexname FROM pg_indexes WHERE tablename = 'pricing_result'")
                .query(String.class).list()).contains("idx_pricing_result_bond_time");
    }

    @Test
    @DisplayName("Every sample bond and the sample curve read back exactly as stored")
    void roundTrip() {
        sampleRequests();

        SAMPLE_BONDS.forEach(bond -> assertThat(bonds.get(bond.bondId())).isEqualTo(bond));
        assertThat(bonds.list(1_000)).hasSize(SAMPLE_BONDS.size());
        assertThat(curves.get(SAMPLE_CURVE.name(), SAMPLE_CURVE.curveDate())).isEqualTo(SAMPLE_CURVE);
        assertThat(curves.get(SAMPLE_CURVE.name(), null)).isEqualTo(SAMPLE_CURVE);
    }

    @Test
    @DisplayName("A coupon with many decimals is stored without rounding")
    void noSilentRounding() {
        BondTerms precise = aBond().bondId("PRECISE").couponRate("0.0712345678901234").faceValue("100.00000001").build();

        bonds.save(precise);

        assertThat(bonds.get("PRECISE")).isEqualTo(precise);
    }

    @Test
    @DisplayName("Same bond or curve again is a no-op; different content is CONFLICT")
    void immutability() {
        BondTerms bond = aBond().build();
        assertThat(bonds.save(bond)).isTrue();
        assertThat(bonds.save(bond)).isFalse();
        assertConflict(() -> bonds.save(aBond().couponRate("0.07").build()));
        assertThat(curves.save(SAMPLE_CURVE)).isTrue();
        assertThat(curves.save(SAMPLE_CURVE)).isFalse();
        assertThat(count("curve_point")).isEqualTo(10);
    }

    @Test
    @DisplayName("A batch stores one run and one row per item, including errors and the curve used")
    void storesBatch() {
        List<PricingRequest> requests = new ArrayList<>(sampleRequests());
        requests.add(new PricingRequest("BAD", "NOPE-WITH-A-VERY-LONG-UNKNOWN-BOND-ID-OVER-32-CHARS", null,
                LocalDate.of(2026, 12, 4), null, QuoteType.YIELD, new BigDecimal("0.07"), null));

        StoredRun stored = batchRuns.price(null, requests);

        assertThat(stored.run().itemCount()).isEqualTo(31);
        assertThat(stored.run().successCount()).isEqualTo(30);
        assertThat(stored.run().errorCount()).isEqualTo(1);
        assertThat(stored.results()).hasSize(31);
        assertThat(stored.results()).extracting(StoredResult::itemIndex).isSorted();
        assertThat(stored.results().get(0).curveName()).isEqualTo(SAMPLE_CURVE.name());
        assertThat(stored.results().get(0).dirtyPrice())
                .isEqualByComparingTo(stored.results().get(0).cleanPrice().add(stored.results().get(0).accruedInterest()));
        assertThat(stored.results().get(30).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(batchRuns.get(stored.run().runId()).results()).isEqualTo(stored.results());
    }

    @Test
    @DisplayName("Extreme but valid results (a huge price at a very negative yield) are stored, not overflowed")
    void extremeValues() {
        BondTerms longBond = aBond().bondId("LONG").maturityDate(LocalDate.of(2056, 1, 15)).build();
        bonds.save(longBond);

        StoredRun stored = batchRuns.price(null, List.of(new PricingRequest("X", "LONG", null,
                LocalDate.of(2026, 12, 4), null, QuoteType.YIELD, new BigDecimal("-1.9"), null)));

        assertThat(stored.run().successCount()).isEqualTo(1);
        assertThat(stored.results().get(0).dirtyPrice()).isGreaterThan(new BigDecimal("1e30"));
    }

    @Test
    @DisplayName("Saving is all or nothing: a failing row leaves no run behind")
    void transaction() {
        StoredResult row = new StoredResult(0, 0, "A", "B", null, com.bondforge.domain.PricingMethod.FROM_YIELD,
                null, null, null, null, null, null, null, null, null, null, null, null, null, "NOT_FOUND", "x", null);

        // Two rows with the same item_index break the unique constraint on the second insert.
        assertThatThrownBy(() -> runRepository.save(new NewRun(null, "0".repeat(64), 0, 2, 1, "test"),
                List.of(row, row))).isInstanceOf(org.springframework.dao.DataAccessException.class);

        assertThat(count("pricing_run")).isZero();
        assertThat(count("pricing_result")).isZero();
    }

    @Test
    @DisplayName("Invariant 15: the same idempotency key twice gives one run; different requests are CONFLICT")
    void idempotency() {
        List<PricingRequest> requests = sampleRequests();

        StoredRun first = batchRuns.price("key-1", requests);
        StoredRun second = batchRuns.price("key-1", requests);

        assertThat(first.replayed()).isFalse();
        assertThat(second.replayed()).isTrue();
        assertThat(second.run()).isEqualTo(first.run());
        assertThat(second.results()).isEqualTo(first.results());
        assertThat(count("pricing_run")).isEqualTo(1);
        assertConflict(() -> batchRuns.price("key-1", requests.subList(0, 5)));
    }

    @Test
    @DisplayName("Invariant 15 under concurrency: 8 threads with one key create exactly one run")
    void concurrentIdempotency() throws Exception {
        List<PricingRequest> requests = sampleRequests();
        CountDownLatch start = new CountDownLatch(1);
        List<Long> runIds = new ArrayList<>();

        try (ExecutorService threads = Executors.newFixedThreadPool(8)) {
            List<Future<Long>> calls = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                calls.add(threads.submit(() -> {
                    start.await();
                    return batchRuns.price("race", requests).run().runId();
                }));
            }
            start.countDown();
            for (Future<Long> call : calls) {
                runIds.add(call.get());
            }
        }

        assertThat(runIds).hasSize(8).containsOnly(runIds.get(0));
        assertThat(count("pricing_run")).isEqualTo(1);
        assertThat(count("pricing_result")).isEqualTo(requests.size());
    }

    @Test
    @DisplayName("History returns the newest results of one bond first, up to the limit")
    void history() {
        List<PricingRequest> requests = sampleRequests();
        batchRuns.price(null, requests);
        StoredRun latest = batchRuns.price(null, requests);

        List<StoredResult> history = batchRuns.history("GSEC-710-2034", 3);

        assertThat(history).hasSize(3).allSatisfy(r -> assertThat(r.bondId()).isEqualTo("GSEC-710-2034"));
        assertThat(history.get(0).runId()).isEqualTo(latest.run().runId());
    }

    @Test
    @DisplayName("An evaluation is stored: bonds, curve and one run with a row per quote")
    void storesEvaluation() {
        EvaluationReport report = evaluation.evaluate(InputData.load(Path.of("data", "sample")));

        assertThat(evaluationStore.save(report)).isEmpty();
        assertThat(evaluationStore.save(report)).as("same data again: no conflicts").isEmpty();

        assertThat(count("bond")).isEqualTo(20);
        assertThat(count("yield_curve")).isEqualTo(1);
        assertThat(count("pricing_run")).isEqualTo(2);
        assertThat(count("pricing_result")).isEqualTo(60);
    }

    @Test
    @DisplayName("Data survives an application restart")
    void survivesRestart() {
        bonds.save(aBond().bondId("KEEP").frequency(Frequency.QUARTERLY).build());

        try (ConfigurableApplicationContext restarted = SpringApplication.run(BondForgeApplication.class,
                withPort(TestDatabase.springArguments()))) {
            assertThat(restarted.getBean(BondService.class).get("KEEP").frequency()).isEqualTo(Frequency.QUARTERLY);
        }
    }

    private static String[] withPort(String[] arguments) {
        String[] all = java.util.Arrays.copyOf(arguments, arguments.length + 1);
        all[arguments.length] = "--server.port=0";
        return all;
    }

    private static void assertConflict(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOf(BondForgeException.class)
                .extracting(e -> ((BondForgeException) e).code()).isEqualTo(ErrorCode.CONFLICT);
    }
}
