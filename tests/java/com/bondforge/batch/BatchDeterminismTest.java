package com.bondforge.batch;

import static org.assertj.core.api.Assertions.assertThat;

import com.bondforge.testsupport.Pricing;
import com.bondforge.testsupport.RandomRequests;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutorService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Invariant 1: the same batch gives identical output with 1, 2 and 8 threads, and on every run. */
@Tag("invariant")
class BatchDeterminismTest {

    @Test
    @DisplayName("Invariant 1: 5,000 random requests (seed 20261206) give identical output with 1, 2 and 8 threads")
    void sameOutputForAnyThreadCount() {
        RandomRequests random = new RandomRequests(20261206L, 500);
        List<PricingRequest> requests = random.next(5_000);

        List<String> oneThread = run(1, requests, random.market());
        List<String> twoThreads = run(2, requests, random.market());
        List<String> eightThreads = run(8, requests, random.market());
        List<String> eightAgain = run(8, requests, random.market());

        assertThat(twoThreads).isEqualTo(oneThread);
        assertThat(eightThreads).isEqualTo(oneThread);
        assertThat(eightAgain).isEqualTo(oneThread);
        long successes = oneThread.stream().filter(line -> line.contains("errorCode=null")).count();
        assertThat(successes).as("most requests price, some fail on purpose").isBetween(4_000L, 4_999L);
    }

    /** Prices the batch and turns every item into its full text form, which shows every digit. */
    private static List<String> run(int threads, List<PricingRequest> requests, MarketContext market) {
        // The queue holds every chunk (5,000 / 3), so exactly this many threads do the pricing.
        try (ExecutorService executor = PricingExecutors.create(threads, 2_000)) {
            // A small chunk size makes the threads interleave as much as possible.
            BatchPricingService service = new BatchPricingService(Pricing.ENGINE, executor,
                    new BatchConfig(3, 50_000, Duration.ofSeconds(60)));
            return service.priceAll(requests, market).items().stream().map(BatchItemResult::toString).toList();
        }
    }
}
