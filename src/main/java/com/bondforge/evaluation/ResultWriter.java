package com.bondforge.evaluation;

import com.bondforge.demand.ArcElasticity;
import com.bondforge.demand.ElasticityResult;
import com.bondforge.domain.CurveAnalysis;
import com.bondforge.domain.PricingResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Writes {@code pricing_results.csv} and {@code demand_results.csv}.
 *
 * <p>The same input gives byte-identical files: rows are in input order, numbers are printed with
 * their fixed scale, and lines end with {@code \n}. Fields containing a comma, quote or newline are
 * quoted as in standard CSV.
 */
public final class ResultWriter {

    public static final String PRICING_FILE = "pricing_results.csv";
    public static final String DEMAND_FILE = "demand_results.csv";

    static final String PRICING_HEADER = "quote_id,bond_id,trade_date,settlement_date,clean_price,accrued_interest,"
            + "dirty_price,yield,macaulay_duration,modified_duration,convexity,dv01,yield_elasticity,curve_name,"
            + "curve_dirty_price,z_spread_bps,solver_iterations,status,error_code,error_message";
    static final String DEMAND_HEADER = "bond_id,elasticity,r_squared,classification,arc_elasticities,"
            + "clearing_price,warning";

    private ResultWriter() {
    }

    public static void write(Path folder, EvaluationReport report) throws IOException {
        Files.createDirectories(folder);
        List<String> pricing = new ArrayList<>();
        pricing.add(PRICING_HEADER);
        report.quotes().forEach(outcome -> pricing.add(pricingRow(outcome)));
        writeLines(folder.resolve(PRICING_FILE), pricing);

        List<String> demand = new ArrayList<>();
        demand.add(DEMAND_HEADER);
        report.demand().forEach(outcome -> demand.add(demandRow(outcome)));
        writeLines(folder.resolve(DEMAND_FILE), demand);
    }

    static void writeLines(Path file, List<String> lines) throws IOException {
        Files.writeString(file, String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
    }

    private static String pricingRow(QuoteOutcome o) {
        List<Object> cells = new ArrayList<>(List.of(o.quote().quoteId(), o.quote().bondId(), o.quote().tradeDate()));
        PricingResult r = o.item().result();
        if (r == null) {
            addBlanks(cells, 14);
        } else {
            CurveAnalysis curve = r.curve();
            addAll(cells, r.settlementDate(), r.cleanPrice(), r.accruedInterest(), r.dirtyPrice(), r.yield(),
                    r.macaulayDuration(), r.modifiedDuration(), r.convexity(), r.dv01(), r.yieldElasticity());
            addAll(cells, curve == null ? null : curve.curveName(), curve == null ? null : curve.curveDirtyPrice(),
                    curve == null ? null : curve.zSpreadBps(), r.solverIterations());
        }
        addAll(cells, o.status(), o.item().errorCode(), o.item().errorMessage());
        return csv(cells);
    }

    private static String demandRow(DemandOutcome o) {
        ElasticityResult r = o.result();
        List<Object> cells = new ArrayList<>(List.of(o.bondId()));
        if (r == null) {
            addBlanks(cells, 5);
            cells.add(o.error());
        } else {
            String arcs = r.arcElasticities().stream().map(ArcElasticity::elasticity)
                    .map(Object::toString).collect(Collectors.joining(";"));
            addAll(cells, r.elasticity(), r.rSquared(), r.classification(), arcs, r.clearingPrice(),
                    String.join("; ", r.warnings()));
        }
        return csv(cells);
    }

    private static void addAll(List<Object> cells, Object... values) {
        for (Object value : values) {
            cells.add(value);
        }
    }

    private static void addBlanks(List<Object> cells, int count) {
        for (int i = 0; i < count; i++) {
            cells.add(null);
        }
    }

    /** Joins cells with commas; null is empty, BigDecimal is printed without exponent. */
    static String csv(List<?> cells) {
        return cells.stream().map(ResultWriter::cell).collect(Collectors.joining(","));
    }

    private static String cell(Object value) {
        if (value == null) {
            return "";
        }
        String text = value instanceof java.math.BigDecimal number ? number.toPlainString() : value.toString();
        if (text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
            return '"' + text.replace("\"", "\"\"") + '"';
        }
        return text;
    }
}
