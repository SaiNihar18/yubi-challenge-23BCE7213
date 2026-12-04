package com.bondforge.evaluation;

import com.bondforge.batch.BatchResult;
import com.bondforge.batch.PricingRequest;
import java.util.List;

/**
 * Everything one evaluation produced.
 *
 * @param input          what was loaded
 * @param requests       the pricing requests, one per quote, in file order
 * @param batches        the batch results (more than one only above the batch size limit)
 * @param quotes         outcome per quote, in file order
 * @param violations     self check failures; empty when everything is right
 * @param demand         elasticity per bond
 * @param pricingNanos   time spent pricing
 * @param checkingNanos  time spent on self checks and demand
 */
public record EvaluationReport(
        InputData input,
        List<PricingRequest> requests,
        List<BatchResult> batches,
        List<QuoteOutcome> quotes,
        List<InvariantViolation> violations,
        List<DemandOutcome> demand,
        long pricingNanos,
        long checkingNanos) {

    public EvaluationReport {
        requests = List.copyOf(requests);
        batches = List.copyOf(batches);
        quotes = List.copyOf(quotes);
        violations = List.copyOf(violations);
        demand = List.copyOf(demand);
    }

    public long successCount() {
        return quotes.stream().filter(q -> q.item().isSuccess()).count();
    }

    public long errorCount() {
        return quotes.size() - successCount();
    }
}
