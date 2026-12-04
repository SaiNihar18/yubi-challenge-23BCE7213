package com.bondforge.evaluation;

import com.bondforge.domain.PricingResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** A short table for the terminal. The full results are in the CSV files. */
public final class ConsoleReport {

    static final int MAX_ROWS = 30;
    private static final String FORMAT = "%-24s %-18s %12s %12s %11s %10s  %s";

    private ConsoleReport() {
    }

    public static List<String> lines(EvaluationReport report) {
        List<String> lines = new ArrayList<>();
        lines.add(row("quote_id", "bond_id", "clean", "dirty", "yield", "mod_dur", "status"));
        report.quotes().stream().limit(MAX_ROWS).forEach(o -> lines.add(quoteRow(o)));
        if (report.quotes().size() > MAX_ROWS) {
            lines.add("... " + (report.quotes().size() - MAX_ROWS) + " more rows in " + ResultWriter.PRICING_FILE);
        }
        lines.add("");
        lines.add("Quotes priced: " + report.successCount() + ", errors: " + report.errorCount()
                + ", input errors: " + report.input().errors().size());
        report.input().errors().forEach(error -> lines.add("  " + error));
        lines.add("Invariant self check: " + (report.violations().isEmpty() ? "PASSED"
                : "FAILED (" + report.violations().size() + " violations)"));
        report.violations().forEach(v -> lines.add("  " + v.quoteId() + ": " + v.check() + " " + v.detail()));
        return lines;
    }

    private static String quoteRow(QuoteOutcome o) {
        PricingResult r = o.item().result();
        if (r == null) {
            return row(o.quote().quoteId(), o.quote().bondId(), "", "", "", "",
                    o.status() + " " + o.item().errorCode());
        }
        return row(o.quote().quoteId(), o.quote().bondId(), r.cleanPrice().toPlainString(),
                r.dirtyPrice().toPlainString(), r.yield().toPlainString(), r.modifiedDuration().toPlainString(),
                o.status());
    }

    private static String row(String... cells) {
        return String.format(Locale.ROOT, FORMAT, (Object[]) cells);
    }
}
