package com.bondforge.batch;

import com.bondforge.calendar.HolidayCalendar;
import com.bondforge.calendar.SettlementCalculator;
import com.bondforge.curve.YieldCurve;
import com.bondforge.domain.BondTerms;
import com.bondforge.domain.PricingResult;
import com.bondforge.domain.Schedule;
import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import com.bondforge.pricing.PricingEngine;
import com.bondforge.schedule.ScheduleGenerator;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReferenceArray;

/**
 * Prices a list of requests in parallel on a fixed thread pool.
 *
 * <p>How it works:
 * <ol>
 *   <li>The list is split into chunks of {@code chunkSize} items; each chunk is one task.</li>
 *   <li>Each task writes the outcome of item i into slot i of a shared array, so the output order
 *       always equals the input order, whatever thread finishes first.</li>
 *   <li>Each item is priced independently and in a fixed order of operations, so the numbers are
 *       identical with 1 thread or 16.</li>
 *   <li>A failing item becomes an error entry for that item only. The rest of the batch goes on.</li>
 *   <li>Schedules are cached per batch in a {@link ConcurrentHashMap}, so many quotes on one bond
 *       build its schedule once. The map is dropped after the batch, so it cannot grow forever.</li>
 *   <li>After the time limit, waiting tasks are cancelled and unfinished items get BATCH_TIMED_OUT.</li>
 * </ol>
 *
 * <p>Thread safety: the engine, the market context, bond terms and schedules are immutable; the only
 * shared mutable things are the schedule map (a concurrent map) and the result array (an
 * {@link AtomicReferenceArray}, whose writes are visible to the thread that reads them).
 */
public final class BatchPricingService {

    private final PricingEngine engine;
    private final ExecutorService executor;
    private final BatchConfig config;

    public BatchPricingService(PricingEngine engine, ExecutorService executor, BatchConfig config) {
        this.engine = Objects.requireNonNull(engine, "engine");
        this.executor = Objects.requireNonNull(executor, "executor");
        this.config = Objects.requireNonNull(config, "config");
    }

    public BatchResult priceAll(List<PricingRequest> requests, MarketContext market) {
        Objects.requireNonNull(requests, "requests");
        Objects.requireNonNull(market, "market");
        if (requests.size() > config.maxBatchSize()) {
            throw new BondForgeException(ErrorCode.BATCH_TOO_LARGE, "batch has " + requests.size()
                    + " items; the limit is " + config.maxBatchSize());
        }
        if (executor.isShutdown()) {
            throw new IllegalStateException("the pricing thread pool has been shut down");
        }
        long started = System.nanoTime();
        long deadline = started + config.timeout().toNanos();
        AtomicReferenceArray<BatchItemResult> results = new AtomicReferenceArray<>(requests.size());
        Map<BondTerms, Schedule> schedules = new ConcurrentHashMap<>();

        List<Future<?>> tasks = new ArrayList<>();
        for (int from = 0; from < requests.size(); from += config.chunkSize()) {
            int chunkStart = from;
            int chunkEnd = Math.min(from + config.chunkSize(), requests.size());
            tasks.add(executor.submit(
                    () -> priceChunk(requests, market, schedules, results, chunkStart, chunkEnd, deadline)));
        }
        if (!awaitAll(tasks, deadline)) {
            tasks.forEach(task -> task.cancel(true));
        }
        List<BatchItemResult> items = collect(requests, results);
        long durationMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
        return BatchResult.of(items, schedules.size(), durationMillis);
    }

    /** Prices items [from, to). Stops early once the deadline has passed or the task is cancelled. */
    private void priceChunk(List<PricingRequest> requests, MarketContext market, Map<BondTerms, Schedule> schedules,
            AtomicReferenceArray<BatchItemResult> results, int from, int to, long deadline) {
        for (int i = from; i < to; i++) {
            if (Thread.currentThread().isInterrupted() || System.nanoTime() - deadline > 0) {
                return;
            }
            results.compareAndSet(i, null, priceOne(i, requests.get(i), market, schedules));
        }
    }

    /** Prices one item. Every exception becomes an error entry for this item only. */
    BatchItemResult priceOne(int index, PricingRequest request, MarketContext market, Map<BondTerms, Schedule> schedules) {
        try {
            BondTerms bond = market.bondFor(request);
            HolidayCalendar calendar = market.calendars().get(bond.calendarId());
            LocalDate settlement = request.settlementDate() != null ? request.settlementDate()
                    : SettlementCalculator.addBusinessDays(request.tradeDate(), bond.settlementLagDays(), calendar);
            Schedule schedule = schedules.computeIfAbsent(bond, terms -> ScheduleGenerator.generate(terms, calendar));
            YieldCurve curve = request.curveName() == null ? null
                    : market.curves().forSettlement(request.curveName(), settlement);
            PricingResult result = switch (request.type()) {
                case YIELD -> engine.priceFromYield(schedule, settlement, request.value().doubleValue(), curve);
                case CLEAN_PRICE -> engine.priceFromCleanPrice(schedule, settlement, request.value(), curve);
            };
            return BatchItemResult.success(index, request.requestId(), result);
        } catch (BondForgeException e) {
            return BatchItemResult.failure(index, request.requestId(), e.code(), e.getMessage());
        } catch (RuntimeException e) {
            return BatchItemResult.failure(index, request.requestId(), ErrorCode.INTERNAL_ERROR,
                    "unexpected " + e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    /** Waits for every task until the deadline. Returns false if time ran out. */
    private static boolean awaitAll(List<Future<?>> tasks, long deadline) {
        try {
            for (Future<?> task : tasks) {
                task.get(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
            }
            return true;
        } catch (TimeoutException e) {
            return false;
        } catch (ExecutionException e) {
            throw new IllegalStateException("a pricing task failed", e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("batch pricing was interrupted", e);
        }
    }

    /**
     * Reads the outcomes in input order. An empty slot was not priced in time: it is marked
     * BATCH_TIMED_OUT with compareAndSet, so a late worker cannot overwrite it afterwards.
     */
    private static List<BatchItemResult> collect(List<PricingRequest> requests,
            AtomicReferenceArray<BatchItemResult> results) {
        List<BatchItemResult> items = new ArrayList<>(requests.size());
        for (int i = 0; i < requests.size(); i++) {
            results.compareAndSet(i, null, BatchItemResult.failure(i, requests.get(i).requestId(),
                    ErrorCode.BATCH_TIMED_OUT, "not priced within the batch time limit"));
            items.add(results.get(i));
        }
        return items;
    }
}
