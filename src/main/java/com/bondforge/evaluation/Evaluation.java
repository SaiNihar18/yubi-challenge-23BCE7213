package com.bondforge.evaluation;

import com.bondforge.batch.BatchItemResult;
import com.bondforge.batch.BatchPricingService;
import com.bondforge.batch.BatchResult;
import com.bondforge.batch.ItemPricer;
import com.bondforge.batch.MarketContext;
import com.bondforge.batch.PricingRequest;
import com.bondforge.calendar.CalendarRegistry;
import com.bondforge.curve.CurveSet;
import com.bondforge.demand.DemandSeries;
import com.bondforge.demand.ElasticityCalculator;
import com.bondforge.domain.BondTerms;
import com.bondforge.domain.Quote;
import com.bondforge.domain.Schedule;
import com.bondforge.error.BondForgeException;
import com.bondforge.pricing.PricingEngine;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Prices every quote of an input folder through the parallel batch service, self-checks each result
 * and analyses demand. It does no database or file work, so it is easy to test.
 */
@Component
public class Evaluation {

    private final BatchPricingService pricing;
    private final PricingEngine engine;

    public Evaluation(BatchPricingService pricing, PricingEngine engine) {
        this.pricing = pricing;
        this.engine = engine;
    }

    public EvaluationReport evaluate(InputData input) {
        MarketContext market = market(input);
        List<PricingRequest> requests = input.quotes().stream().map(PricingRequest::fromQuote).toList();

        long started = System.nanoTime();
        List<BatchResult> batches = priceInBatches(requests, market);
        long pricingNanos = System.nanoTime() - started;

        started = System.nanoTime();
        List<InvariantViolation> violations = new ArrayList<>();
        List<QuoteOutcome> quotes = outcomes(input.quotes(), requests, batches, market, violations);
        List<DemandOutcome> demand = input.demand().stream().map(Evaluation::analyse).toList();
        long checkingNanos = System.nanoTime() - started;

        return new EvaluationReport(input, requests, batches, quotes, violations, demand, pricingNanos, checkingNanos);
    }

    private static MarketContext market(InputData input) {
        Map<String, BondTerms> bonds = input.bonds().stream()
                .collect(Collectors.toMap(BondTerms::bondId, Function.identity()));
        return new MarketContext(bonds, CalendarRegistry.of(input.holidays()), new CurveSet(input.curves()));
    }

    /** Splits very large inputs so each batch stays within the batch size limit. */
    private List<BatchResult> priceInBatches(List<PricingRequest> requests, MarketContext market) {
        List<BatchResult> batches = new ArrayList<>();
        int size = pricing.maxBatchSize();
        for (int from = 0; from < requests.size(); from += size) {
            batches.add(pricing.priceAll(requests.subList(from, Math.min(from + size, requests.size())), market));
        }
        return batches;
    }

    private List<QuoteOutcome> outcomes(List<Quote> quotes, List<PricingRequest> requests, List<BatchResult> batches,
            MarketContext market, List<InvariantViolation> violations) {
        InvariantSelfCheck selfCheck = new InvariantSelfCheck(engine.config());
        List<BatchItemResult> items = batches.stream().flatMap(batch -> batch.items().stream()).toList();
        Map<BondTerms, Schedule> schedules = new HashMap<>();
        List<QuoteOutcome> outcomes = new ArrayList<>(quotes.size());
        for (int i = 0; i < quotes.size(); i++) {
            BatchItemResult item = items.get(i);
            List<InvariantViolation> found = List.of();
            if (item.isSuccess()) {
                PricingRequest request = requests.get(i);
                Schedule schedule = ItemPricer.prepare(market.bondFor(request), request.tradeDate(),
                        request.settlementDate(), null, market, schedules).schedule();
                found = selfCheck.check(item.requestId(), item.result(), schedule);
                violations.addAll(found);
            }
            outcomes.add(new QuoteOutcome(quotes.get(i), item, !found.isEmpty()));
        }
        return outcomes;
    }

    private static DemandOutcome analyse(DemandSeries series) {
        try {
            return new DemandOutcome(series.bondId(),
                    ElasticityCalculator.calculate(series.points(), series.issueSize()), null);
        } catch (BondForgeException e) {
            return new DemandOutcome(series.bondId(), null, e.code() + ": " + e.getMessage());
        }
    }
}
