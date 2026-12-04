package com.bondforge.evaluation;

import com.bondforge.config.AppProperties;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ExitCodeGenerator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * The one-command run ({@code app.mode=evaluate}): load the data folder, price every quote, check
 * invariants, store the run, write the result files and set the exit code.
 *
 * <p>Exit code: 0 when every self check passed (bad input rows are reported, not fatal); 1 when an
 * invariant failed; 2 when there was nothing to evaluate (no bonds or no quotes could be loaded).
 */
@Component
@ConditionalOnProperty(name = "app.mode", havingValue = "evaluate")
public class EvaluationRunner implements ApplicationRunner, ExitCodeGenerator {

    public static final int EXIT_OK = 0;
    public static final int EXIT_INVARIANT_FAILED = 1;
    public static final int EXIT_NOTHING_TO_EVALUATE = 2;

    private static final Logger LOG = LoggerFactory.getLogger(EvaluationRunner.class);

    private final AppProperties properties;
    private final Evaluation evaluation;
    private final EvaluationStore store;
    private int exitCode = EXIT_OK;

    public EvaluationRunner(AppProperties properties, Evaluation evaluation, EvaluationStore store) {
        this.properties = properties;
        this.evaluation = evaluation;
        this.store = store;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        long started = System.nanoTime();
        InputData input = InputData.load(Path.of(properties.dataDir()));
        long loadNanos = System.nanoTime() - started;

        EvaluationReport report = evaluation.evaluate(input);

        started = System.nanoTime();
        List<String> storeWarnings = properties.persistResults() ? store.save(report) : List.of();
        long databaseNanos = System.nanoTime() - started;

        Path output = Path.of(properties.outputDir());
        started = System.nanoTime();
        ResultWriter.write(output, report);
        long writeNanos = System.nanoTime() - started;
        SummaryWriter.write(output, properties.dataDir(), report,
                new RunTimings(loadNanos, report.pricingNanos() + report.checkingNanos(), databaseNanos, writeNanos),
                storeWarnings);

        ConsoleReport.lines(report).forEach(System.out::println);
        System.out.println("Results written to " + output.toAbsolutePath());
        exitCode = exitCodeFor(report);
        LOG.info("Evaluation finished with exit code {}", exitCode);
    }

    static int exitCodeFor(EvaluationReport report) {
        if (!report.input().canEvaluate()) {
            return EXIT_NOTHING_TO_EVALUATE;
        }
        return report.violations().isEmpty() ? EXIT_OK : EXIT_INVARIANT_FAILED;
    }

    @Override
    public int getExitCode() {
        return exitCode;
    }
}
