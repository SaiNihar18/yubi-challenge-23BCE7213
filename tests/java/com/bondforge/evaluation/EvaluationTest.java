package com.bondforge.evaluation;

import static com.bondforge.domain.BondTermsBuilder.aBond;
import static org.assertj.core.api.Assertions.assertThat;

import com.bondforge.batch.BatchConfig;
import com.bondforge.batch.BatchPricingService;
import com.bondforge.batch.PricingExecutors;
import com.bondforge.domain.PricingResult;
import com.bondforge.domain.Schedule;
import com.bondforge.error.ErrorCode;
import com.bondforge.pricing.PricingConfig;
import com.bondforge.testsupport.Pricing;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.ExecutorService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class EvaluationTest {

    private static final ExecutorService EXECUTOR = PricingExecutors.create(4, 16);

    @AfterAll
    static void closeExecutor() {
        EXECUTOR.close();
    }

    private static Evaluation evaluation(int maxBatchSize) {
        BatchPricingService batch = new BatchPricingService(Pricing.ENGINE, EXECUTOR,
                new BatchConfig(8, maxBatchSize, Duration.ofSeconds(60)));
        return new Evaluation(batch, Pricing.ENGINE);
    }

    private static EvaluationReport sample(int maxBatchSize) {
        return evaluation(maxBatchSize).evaluate(InputData.load(Path.of("data", "sample")));
    }

    @Test
    @DisplayName("Sample data: all 30 quotes price, no input errors, no invariant violations, 3 demand fits")
    void sampleData() {
        EvaluationReport report = sample(50_000);

        assertThat(report.input().errors()).isEmpty();
        assertThat(report.successCount()).isEqualTo(30);
        assertThat(report.errorCount()).isZero();
        assertThat(report.violations()).isEmpty();
        assertThat(report.demand()).hasSize(3).allSatisfy(d -> assertThat(d.error()).isNull());
        assertThat(report.input().canEvaluate()).isTrue();
        assertThat(EvaluationRunner.exitCodeFor(report)).isEqualTo(EvaluationRunner.EXIT_OK);
    }

    @Test
    @DisplayName("Above the batch size limit the quotes are split into several batches, same results")
    void splitsLargeInputs() {
        EvaluationReport split = sample(7);

        assertThat(split.batches()).hasSize(5);
        assertThat(split.quotes()).extracting(q -> q.item().result())
                .isEqualTo(sample(50_000).quotes().stream().map(q -> q.item().result()).toList());
    }

    @Test
    @DisplayName("Edge data: bad rows and quotes are reported, and the run still succeeds")
    void edgeData() {
        EvaluationReport report = evaluation(50_000).evaluate(InputData.load(Path.of("data", "edge_cases")));

        assertThat(report.input().errors()).isNotEmpty();
        assertThat(report.errorCount()).isEqualTo(8);
        assertThat(report.quotes()).filteredOn(q -> !q.item().isSuccess())
                .extracting(q -> q.item().errorCode())
                .contains(ErrorCode.INVALID_SETTLEMENT, ErrorCode.YIELD_OUT_OF_RANGE, ErrorCode.STALE_CURVE);
        assertThat(report.violations()).isEmpty();
        assertThat(report.demand()).filteredOn(d -> d.error() != null).hasSize(3);
        assertThat(EvaluationRunner.exitCodeFor(report)).isEqualTo(EvaluationRunner.EXIT_OK);
    }

    @Test
    @DisplayName("Nothing to evaluate (missing folder) gives exit code 2")
    void nothingToEvaluate() {
        EvaluationReport report = evaluation(50_000).evaluate(InputData.load(Path.of("data", "no-such-folder")));

        assertThat(report.input().canEvaluate()).isFalse();
        assertThat(report.input().errors()).extracting(Object::toString)
                .anyMatch(error -> error.startsWith("bonds.csv:0: file not found"));
        assertThat(EvaluationRunner.exitCodeFor(report)).isEqualTo(EvaluationRunner.EXIT_NOTHING_TO_EVALUATE);
    }

    @Test
    @DisplayName("The self check accepts a correct result and catches broken ones")
    void selfCheckCatchesViolations() {
        Schedule schedule = Pricing.schedule(aBond().build());
        PricingResult good = Pricing.ENGINE.priceFromYield(schedule, LocalDate.of(2026, 3, 10), 0.06);
        InvariantSelfCheck check = new InvariantSelfCheck(PricingConfig.withDefaults("t"));

        assertThat(check.check("q", good, schedule)).isEmpty();

        PricingResult brokenSum = copy(good, good.cleanPrice().add(BigDecimal.ONE), good.accruedInterest());
        assertThat(check.check("q", brokenSum, schedule)).extracting(InvariantViolation::check)
                .contains("dirty = clean + accrued");
        BigDecimal tooMuch = new BigDecimal("4.000000");
        PricingResult brokenAccrued = copy(good, good.dirtyPrice().subtract(tooMuch), tooMuch);
        assertThat(check.check("q", brokenAccrued, schedule)).extracting(InvariantViolation::check)
                .containsExactly("accrued between 0 and one coupon");
        EvaluationReport failing = new EvaluationReport(InputData.load(Path.of("data", "sample")), List.of(),
                List.of(), List.of(), check.check("q", brokenSum, schedule), List.of(), 0, 0);
        assertThat(EvaluationRunner.exitCodeFor(failing)).isEqualTo(EvaluationRunner.EXIT_INVARIANT_FAILED);
    }

    private static PricingResult copy(PricingResult r, BigDecimal clean, BigDecimal accrued) {
        return new PricingResult(r.bondId(), r.settlementDate(), r.method(), clean, accrued, r.dirtyPrice(),
                r.accruedAmount(), r.settlementAmount(), r.yield(), r.macaulayDuration(), r.modifiedDuration(),
                r.convexity(), r.dv01(), r.yieldElasticity(), r.solverIterations(), r.curve(), r.engineVersion());
    }

    @Test
    @DisplayName("CSV cells with commas or quotes are quoted; numbers print without exponent")
    void csvEscaping() {
        assertThat(ResultWriter.csv(java.util.Arrays.asList("a,b", "say \"x\"", null, new BigDecimal("1E+3"))))
                .isEqualTo("\"a,b\",\"say \"\"x\"\"\",,1000");
    }
}
