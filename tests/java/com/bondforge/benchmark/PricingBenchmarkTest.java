package com.bondforge.benchmark;

import static com.bondforge.domain.BondTermsBuilder.aBond;
import static org.assertj.core.api.Assertions.assertThat;

import com.bondforge.batch.BatchConfig;
import com.bondforge.batch.BatchPricingService;
import com.bondforge.batch.BatchResult;
import com.bondforge.batch.MarketContext;
import com.bondforge.batch.PricingExecutors;
import com.bondforge.batch.PricingRequest;
import com.bondforge.calendar.CalendarRegistry;
import com.bondforge.curve.CurveSet;
import com.bondforge.domain.BondTerms;
import com.bondforge.domain.Frequency;
import com.bondforge.domain.PricingResult;
import com.bondforge.domain.Schedule;
import com.bondforge.evaluation.InputData;
import com.bondforge.schedule.ScheduleGenerator;
import com.bondforge.testsupport.Pricing;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Simple benchmark harness (plan L8): warm up, then measure. Writes {@code benchmarks/RESULTS.md}.
 * Excluded from the normal build; run with {@code make bench}.
 */
@Tag("benchmark")
class PricingBenchmarkTest {

    private static final int WARM_UP = 20_000;
    private static final int SAMPLES = 100_000;
    private static final int BATCH_SIZE = 100_000;
    private static final int BATCH_RUNS = 5;
    private static final LocalDate SETTLEMENT = LocalDate.of(2026, 12, 7);

    /** Results are added here so the JIT cannot remove the work being measured. */
    private long sink;

    private final List<String> report = new ArrayList<>();

    @Test
    @DisplayName("Benchmark latency, solver and batch throughput, and write benchmarks/RESULTS.md")
    void benchmark() throws IOException {
        header();
        latency();
        solver();
        throughput();
        limits();
        Path file = Path.of("benchmarks", "RESULTS.md");
        Files.createDirectories(file.getParent());
        Files.writeString(file, String.join("\n", report) + "\n", StandardCharsets.UTF_8);
        report.forEach(System.out::println);
        assertThat(sink).isNotZero();
    }

    private void header() {
        report.add("# Benchmark results");
        report.add("");
        report.add("Written by `make bench`. Date: " + LocalDate.now() + ".");
        report.add("");
        report.add("## Machine");
        report.add("");
        report.addAll(MachineInfo.lines());
    }

    private static BondTerms tenYear() {
        return aBond().bondId("TEN-YEAR").couponRate("0.071").maturityDate(LocalDate.of(2036, 1, 15)).build();
    }

    private static BondTerms thirtyYearMonthly() {
        return aBond().bondId("MONTHLY-30Y").couponRate("0.074").frequency(Frequency.MONTHLY)
                .maturityDate(LocalDate.of(2056, 1, 15)).build();
    }

    private void latency() {
        report.add("");
        report.add("## Single pricing latency (one thread, microseconds)");
        report.add("");
        report.add("Price from yield: price, accrued interest, risk measures and rounding. "
                + SAMPLES + " measured calls after " + WARM_UP + " warm-up calls.");
        report.add("");
        report.add("| Case | p50 | p95 | p99 | max |");
        report.add("|---|---|---|---|---|");
        for (BondTerms bond : List.of(tenYear(), thirtyYearMonthly())) {
            String name = bond.frequency() == Frequency.MONTHLY
                    ? "30-year monthly (360 cash flows)" : "10-year semi-annual (20 cash flows)";
            Schedule schedule = Pricing.schedule(bond);
            measure(name + ", schedule ready", i -> Pricing.ENGINE.priceFromYield(schedule, SETTLEMENT, yieldFor(i)));
            measure(name + ", including schedule build", i -> Pricing.ENGINE.priceFromYield(
                    ScheduleGenerator.generate(bond, Pricing.WEEKENDS), SETTLEMENT, yieldFor(i)));
        }
    }

    private static double yieldFor(int i) {
        return 0.06 + (i % 200) * 0.0001;
    }

    private void measure(String name, Function<Integer, PricingResult> call) {
        for (int i = 0; i < WARM_UP; i++) {
            sink += call.apply(i).dirtyPrice().unscaledValue().intValue();
        }
        long[] nanos = new long[SAMPLES];
        for (int i = 0; i < SAMPLES; i++) {
            long start = System.nanoTime();
            PricingResult result = call.apply(i);
            nanos[i] = System.nanoTime() - start;
            sink += result.dirtyPrice().unscaledValue().intValue();
        }
        Arrays.sort(nanos);
        report.add(String.format(Locale.ROOT, "| %s | %.1f | %.1f | %.1f | %.1f |", name, percentile(nanos, 50),
                percentile(nanos, 95), percentile(nanos, 99), nanos[nanos.length - 1] / 1e3));
    }

    /** Nearest-rank percentile of sorted samples, in microseconds. */
    private static double percentile(long[] sorted, int percent) {
        int rank = (int) StrictMath.ceil(percent / 100.0 * sorted.length);
        return sorted[rank - 1] / 1e3;
    }

    private void solver() {
        report.add("");
        report.add("## Yield from clean price (solver)");
        report.add("");
        report.add("Clean prices from 85 to 115. Time includes accrued interest, solving, risk and rounding.");
        report.add("");
        report.add("| Case | mean time (us) | mean iterations | max iterations |");
        report.add("|---|---|---|---|");
        for (BondTerms bond : List.of(tenYear(), thirtyYearMonthly())) {
            Schedule schedule = Pricing.schedule(bond);
            Function<Integer, PricingResult> call = i -> Pricing.ENGINE.priceFromCleanPrice(
                    schedule, SETTLEMENT, BigDecimal.valueOf(8_500 + i % 3_001, 2));
            for (int i = 0; i < WARM_UP; i++) {
                sink += call.apply(i).solverIterations();
            }
            long iterations = 0;
            int most = 0;
            long start = System.nanoTime();
            for (int i = 0; i < SAMPLES; i++) {
                int used = call.apply(i).solverIterations();
                iterations += used;
                most = used > most ? used : most;
            }
            double micros = (System.nanoTime() - start) / 1e3 / SAMPLES;
            sink += iterations;
            report.add(String.format(Locale.ROOT, "| %s | %.1f | %.2f | %d |",
                    bond.frequency() == Frequency.MONTHLY ? "30-year monthly" : "10-year semi-annual",
                    micros, (double) iterations / SAMPLES, most));
        }
    }

    /** The 30 sample quotes repeated: 20 bonds, prices and yields, some with a z-spread. */
    private void throughput() {
        InputData data = InputData.load(Path.of("data", "sample"));
        MarketContext market = new MarketContext(
                data.bonds().stream().collect(Collectors.toMap(BondTerms::bondId, Function.identity())),
                CalendarRegistry.of(data.holidays()), new CurveSet(data.curves()));
        List<PricingRequest> requests = new ArrayList<>(BATCH_SIZE);
        for (int i = 0; i < BATCH_SIZE; i++) {
            requests.add(PricingRequest.fromQuote(data.quotes().get(i % data.quotes().size())));
        }
        report.add("");
        report.add("## Batch throughput");
        report.add("");
        report.add(BATCH_SIZE + " items made by repeating the 30 sample quotes (20 bonds, clean prices and yields, "
                + "some with a curve and z-spread), chunk size " + BatchConfig.DEFAULT_CHUNK_SIZE + ". "
                + "Median of " + BATCH_RUNS + " runs after 2 warm-up runs.");
        report.add("");
        report.add("| Threads | median time (ms) | pricings per second | speedup |");
        report.add("|---|---|---|---|");
        int cores = Runtime.getRuntime().availableProcessors();
        double oneThread = 0;
        for (int threads : new TreeSet<>(List.of(1, 2, 4, cores))) {
            double millis = medianBatchMillis(threads, requests, () -> market);
            oneThread = threads == 1 ? millis : oneThread;
            report.add(String.format(Locale.ROOT, "| %d | %.0f | %.0f | %.2f |", threads, millis,
                    BATCH_SIZE / (millis / 1e3), oneThread / millis));
        }
    }

    private double medianBatchMillis(int threads, List<PricingRequest> requests, Supplier<MarketContext> market) {
        // The queue holds every chunk, so the calling thread never prices one and "threads" is exact.
        int queueForAllChunks = BATCH_SIZE / BatchConfig.DEFAULT_CHUNK_SIZE + 1;
        try (ExecutorService executor = PricingExecutors.create(threads, queueForAllChunks)) {
            BatchPricingService service = new BatchPricingService(Pricing.ENGINE, executor,
                    new BatchConfig(BatchConfig.DEFAULT_CHUNK_SIZE, BATCH_SIZE, Duration.ofMinutes(5)));
            double[] millis = new double[BATCH_RUNS];
            for (int run = -2; run < BATCH_RUNS; run++) {
                long start = System.nanoTime();
                BatchResult result = service.priceAll(requests, market.get());
                if (run >= 0) {
                    millis[run] = (System.nanoTime() - start) / 1e6;
                }
                assertThat(result.successCount()).isEqualTo(BATCH_SIZE);
                sink += result.successCount();
            }
            Arrays.sort(millis);
            return millis[BATCH_RUNS / 2];
        }
    }

    private void limits() {
        report.add("");
        report.add("## Limits of this method");
        report.add("");
        report.add("- A simple harness, not JMH. JIT compilation and garbage collection can affect results.");
        report.add("- A laptop with other programs running (editor, language server) and variable clock speed.");
        report.add("- Latency includes the cost of `System.nanoTime` itself, and its timer resolution.");
        report.add("- `max` is usually a garbage collection or scheduling pause, not pricing work.");
        report.add("- Throughput covers pricing only: no file, network or database time.");
        report.add("- This CPU mixes fast and efficiency cores, so speedup is not expected to be linear.");
        report.add("- The queue was sized so the submitting thread does no pricing and thread counts are exact. "
                + "With the default queue of 64 it also prices when the queue is full.");
    }
}
