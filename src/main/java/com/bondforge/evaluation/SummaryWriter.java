package com.bondforge.evaluation;

import com.bondforge.marketdata.LoadError;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Writes {@code summary.md}: input counts, successes and errors, self check results, time split,
 * throughput and the machine it ran on. Timings differ between runs, so this file is not expected
 * to be identical across runs.
 */
public final class SummaryWriter {

    public static final String SUMMARY_FILE = "summary.md";

    private SummaryWriter() {
    }

    public static void write(Path folder, String dataDir, EvaluationReport report, RunTimings timings,
            List<String> storeWarnings) throws IOException {
        List<String> lines = new ArrayList<>();
        counts(lines, dataDir, report);
        selfCheck(lines, report);
        timing(lines, report, timings);
        problems(lines, report.input().errors(), storeWarnings);
        ResultWriter.writeLines(folder.resolve(SUMMARY_FILE), lines);
    }

    private static void counts(List<String> lines, String dataDir, EvaluationReport report) {
        InputData in = report.input();
        lines.add("# Evaluation summary");
        lines.add("");
        lines.add("Data folder: `" + dataDir + "`");
        lines.add("");
        lines.add("| Input | Loaded |");
        lines.add("|---|---|");
        lines.add("| Bonds | " + in.bonds().size() + " |");
        lines.add("| Quotes | " + in.quotes().size() + " |");
        lines.add("| Curves | " + in.curves().size() + " |");
        lines.add("| Holiday calendars | " + in.holidays().size() + " |");
        lines.add("| Demand series | " + in.demand().size() + " |");
        lines.add("| Rows or files with errors | " + in.errors().size() + " |");
        lines.add("");
        lines.add("Quotes priced: " + report.successCount() + ". Quotes with an error: " + report.errorCount() + ".");
    }

    private static void selfCheck(List<String> lines, EvaluationReport report) {
        lines.add("");
        lines.add("## Invariant self check");
        lines.add("");
        if (report.violations().isEmpty()) {
            lines.add("PASSED: all " + report.successCount() + " results satisfy every invariant.");
            return;
        }
        lines.add("FAILED: " + report.violations().size() + " violations.");
        report.violations().forEach(v -> lines.add("- " + v.quoteId() + ": " + v.check() + " (" + v.detail() + ")"));
    }

    private static void timing(List<String> lines, EvaluationReport report, RunTimings t) {
        double pricingSeconds = report.pricingNanos() / 1e9;
        double perSecond = pricingSeconds > 0 ? report.quotes().size() / pricingSeconds : 0;
        lines.add("");
        lines.add("## Time");
        lines.add("");
        lines.add("| Part | Milliseconds |");
        lines.add("|---|---|");
        lines.add("| Load | " + millis(t.loadNanos()) + " |");
        lines.add("| Compute (pricing, self check, demand) | " + millis(t.computeNanos()) + " |");
        lines.add("| Database | " + millis(t.databaseNanos()) + " |");
        lines.add("| Write result files | " + millis(t.writeNanos()) + " |");
        lines.add("");
        lines.add(String.format(Locale.ROOT, "Pricing throughput: %.0f quotes per second (%d quotes, one run, "
                + "includes warm-up; see benchmarks for measured performance).", perSecond, report.quotes().size()));
        lines.add("");
        lines.add("Java " + System.getProperty("java.version") + ", " + Runtime.getRuntime().availableProcessors()
                + " cores, " + System.getProperty("os.name") + " " + System.getProperty("os.arch") + ".");
    }

    private static void problems(List<String> lines, List<LoadError> errors, List<String> storeWarnings) {
        if (!errors.isEmpty()) {
            lines.add("");
            lines.add("## Input errors");
            lines.add("");
            errors.forEach(error -> lines.add("- " + error));
        }
        if (!storeWarnings.isEmpty()) {
            lines.add("");
            lines.add("## Database warnings");
            lines.add("");
            storeWarnings.forEach(warning -> lines.add("- " + warning));
        }
    }

    private static String millis(long nanos) {
        return String.format(Locale.ROOT, "%.1f", nanos / 1e6);
    }
}
