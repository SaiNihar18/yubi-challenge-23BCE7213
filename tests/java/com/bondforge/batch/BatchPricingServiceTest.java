package com.bondforge.batch;

import static com.bondforge.domain.BondTermsBuilder.aBond;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bondforge.calendar.CalendarRegistry;
import com.bondforge.calendar.HolidayCalendar;
import com.bondforge.calendar.WeekendCalendar;
import com.bondforge.curve.CurvePoint;
import com.bondforge.curve.CurveSet;
import com.bondforge.curve.YieldCurve;
import com.bondforge.domain.BondTerms;
import com.bondforge.domain.QuoteType;
import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import com.bondforge.testsupport.Pricing;
import com.bondforge.testsupport.RandomRequests;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class BatchPricingServiceTest {

    private static final LocalDate TRADE = LocalDate.of(2026, 12, 4);
    private static final BondTerms BOND = aBond().bondId("B1").build();
    private static final HolidayCalendar BROKEN = date -> {
        throw new IllegalStateException("broken calendar");
    };
    private static final YieldCurve CURVE = new YieldCurve("C", LocalDate.of(2026, 12, 4),
            List.of(new CurvePoint(1, 0.06), new CurvePoint(10, 0.07)));
    private static final MarketContext MARKET = new MarketContext(Map.of("B1", BOND),
            new CalendarRegistry(Map.of(WeekendCalendar.ID, new WeekendCalendar(), "BROKEN", BROKEN)),
            new CurveSet(List.of(CURVE)));

    private final ExecutorService executor = PricingExecutors.create(4, 8);

    @AfterEach
    void closeExecutor() {
        executor.close();
    }

    private BatchPricingService service(BatchConfig config) {
        return new BatchPricingService(Pricing.ENGINE, executor, config);
    }

    private static PricingRequest yieldRequest(String id, double yield) {
        return new PricingRequest(id, "B1", null, TRADE, null, QuoteType.YIELD, BigDecimal.valueOf(yield), null);
    }

    /** 0.0100, 0.0101, 0.0102, ... built from exact decimals, so each item has its own yield. */
    private static BigDecimal yieldFor(int i) {
        return new BigDecimal("0.01").add(BigDecimal.valueOf(i, 4));
    }

    @Test
    @DisplayName("Results come back in input order, item i for request i")
    void keepsOrder() {
        List<PricingRequest> requests = new ArrayList<>();
        for (int i = 0; i < 1_000; i++) {
            requests.add(new PricingRequest("R" + i, "B1", null, TRADE, null, QuoteType.YIELD, yieldFor(i), null));
        }

        BatchResult result = service(new BatchConfig(7, 50_000, Duration.ofSeconds(60))).priceAll(requests, MARKET);

        assertThat(result.items()).hasSize(1_000);
        for (int i = 0; i < 1_000; i++) {
            assertThat(result.items().get(i).index()).isEqualTo(i);
            assertThat(result.items().get(i).requestId()).isEqualTo("R" + i);
            assertThat(result.items().get(i).result().yield()).isEqualByComparingTo(yieldFor(i));
        }
        assertThat(result.successCount()).isEqualTo(1_000);
        assertThat(result.scheduleCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Bad items get their own error; the rest of the batch still prices")
    void isolatesErrors() {
        BondTerms brokenCalendar = aBond().bondId("B2").calendarId("BROKEN").build();
        List<PricingRequest> requests = List.of(
                yieldRequest("OK-1", 0.06),
                new PricingRequest("UNKNOWN", "NOPE", null, TRADE, null, QuoteType.YIELD, BigDecimal.ONE, null),
                new PricingRequest("IMPOSSIBLE", "B1", null, TRADE, null, QuoteType.CLEAN_PRICE, new BigDecimal("100000"), null),
                new PricingRequest("BUG", null, brokenCalendar, TRADE, null, QuoteType.YIELD, BigDecimal.ONE, null),
                new PricingRequest("NO-CURVE", "B1", null, TRADE, null, QuoteType.YIELD, BigDecimal.ONE, "MISSING"),
                yieldRequest("OK-2", 0.07));

        BatchResult result = service(BatchConfig.defaults()).priceAll(requests, MARKET);

        assertThat(result.items()).extracting(BatchItemResult::errorCode).containsExactly(null, ErrorCode.NOT_FOUND,
                ErrorCode.YIELD_OUT_OF_RANGE, ErrorCode.INTERNAL_ERROR, ErrorCode.NOT_FOUND, null);
        assertThat(result.items().get(3).errorMessage()).isEqualTo("unexpected IllegalStateException: broken calendar");
        assertThat(result.successCount()).isEqualTo(2);
        assertThat(result.errorCount()).isEqualTo(4);
    }

    @Test
    @DisplayName("Inline bond terms, an explicit settlement date and a curve are all used")
    void inlineBondAndCurve() {
        BondTerms inline = aBond().bondId("INLINE").couponRate("0.08").build();
        PricingRequest request = new PricingRequest("X", null, inline, TRADE, LocalDate.of(2026, 12, 8),
                QuoteType.YIELD, new BigDecimal("0.07"), "C");

        BatchItemResult item = service(BatchConfig.defaults()).priceAll(List.of(request), MARKET).items().get(0);

        assertThat(item.result().bondId()).isEqualTo("INLINE");
        assertThat(item.result().settlementDate()).isEqualTo("2026-12-08");
        assertThat(item.result().curve().curveName()).isEqualTo("C");
        assertThat(item.result()).isEqualTo(Pricing.ENGINE.priceFromYield(Pricing.schedule(inline),
                LocalDate.of(2026, 12, 8), 0.07, CURVE));
    }

    @Test
    @DisplayName("An empty batch gives an empty result")
    void emptyBatch() {
        BatchResult result = service(BatchConfig.defaults()).priceAll(List.of(), MARKET);

        assertThat(result.items()).isEmpty();
        assertThat(result.successCount()).isZero();
    }

    @Test
    @DisplayName("A batch over the size limit is refused with BATCH_TOO_LARGE; at the limit it is fine")
    void sizeLimit() {
        BatchPricingService limited = service(new BatchConfig(256, 3, Duration.ofSeconds(60)));
        List<PricingRequest> three = List.of(yieldRequest("A", 0.05), yieldRequest("B", 0.05), yieldRequest("C", 0.05));

        assertThat(limited.priceAll(three, MARKET).successCount()).isEqualTo(3);
        List<PricingRequest> four = new ArrayList<>(three);
        four.add(yieldRequest("D", 0.05));
        assertThatThrownBy(() -> limited.priceAll(four, MARKET))
                .isInstanceOf(BondForgeException.class)
                .hasMessage("batch has 4 items; the limit is 3")
                .extracting(e -> ((BondForgeException) e).code()).isEqualTo(ErrorCode.BATCH_TOO_LARGE);
    }

    @Test
    @DisplayName("At the time limit, unfinished items get BATCH_TIMED_OUT; finished ones keep their result")
    void timeout() {
        RandomRequests random = new RandomRequests(20261206L, 200);
        List<PricingRequest> requests = random.next(50_000);

        BatchResult result = service(new BatchConfig(64, 50_000, Duration.ofMillis(1))).priceAll(requests, random.market());

        assertThat(result.items()).hasSize(50_000).doesNotContainNull();
        assertThat(result.items()).filteredOn(i -> i.errorCode() == ErrorCode.BATCH_TIMED_OUT).isNotEmpty();
        for (int i = 0; i < requests.size(); i++) {
            assertThat(result.items().get(i).requestId()).isEqualTo(requests.get(i).requestId());
        }
    }

    @Test
    @DisplayName("A shut-down pool is refused instead of hanging until the time limit")
    void shutDownPool() {
        executor.shutdown();

        assertThatThrownBy(() -> service(BatchConfig.defaults()).priceAll(List.of(yieldRequest("A", 0.05)), MARKET))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("The pool has a fixed size (cores when 0), a bounded queue and caller-runs back-pressure")
    void executorShape() {
        ThreadPoolExecutor pool = PricingExecutors.create(0, 10);
        try {
            assertThat(pool.getCorePoolSize()).isEqualTo(Runtime.getRuntime().availableProcessors());
            assertThat(pool.getMaximumPoolSize()).isEqualTo(pool.getCorePoolSize());
            assertThat(pool.getQueue().remainingCapacity()).isEqualTo(10);
            assertThat(pool.getRejectedExecutionHandler()).isInstanceOf(ThreadPoolExecutor.CallerRunsPolicy.class);
        } finally {
            pool.close();
        }
        assertThatThrownBy(() -> PricingExecutors.threadCount(-1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new BatchConfig(0, 1, Duration.ofSeconds(1))).isInstanceOf(IllegalArgumentException.class);
    }
}
