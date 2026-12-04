package com.bondforge.evaluation;

import com.bondforge.batch.BatchResult;
import com.bondforge.curve.YieldCurve;
import com.bondforge.domain.BondTerms;
import com.bondforge.error.BondForgeException;
import com.bondforge.service.BatchRunService;
import com.bondforge.service.BondService;
import com.bondforge.service.CurveService;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Saves an evaluation in the database: the bonds, the curves and the pricing run.
 *
 * <p>Stored bonds and curves are never changed. If the database already holds different terms
 * under the same id (an earlier run on other data), that is reported as a warning. The results of
 * this run are still computed from the files.
 */
@Component
public class EvaluationStore {

    private final BondService bonds;
    private final CurveService curves;
    private final BatchRunService runs;

    public EvaluationStore(BondService bonds, CurveService curves, BatchRunService runs) {
        this.bonds = bonds;
        this.curves = curves;
        this.runs = runs;
    }

    /** @return warnings about data that could not be stored */
    public List<String> save(EvaluationReport report) {
        List<String> warnings = new ArrayList<>();
        for (BondTerms bond : report.input().bonds()) {
            store(() -> bonds.save(bond), warnings);
        }
        for (YieldCurve curve : report.input().curves()) {
            store(() -> curves.save(curve), warnings);
        }
        int from = 0;
        for (BatchResult batch : report.batches()) {
            runs.record(report.requests().subList(from, from + batch.items().size()), batch);
            from += batch.items().size();
        }
        return warnings;
    }

    private static void store(Runnable save, List<String> warnings) {
        try {
            save.run();
        } catch (BondForgeException conflict) {
            warnings.add("not stored: " + conflict.getMessage());
        }
    }
}
