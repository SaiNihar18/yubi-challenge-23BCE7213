package com.bondforge.batch;

import java.util.List;

/**
 * All item outcomes of a batch, in the same order as the requests, plus simple statistics.
 *
 * @param items          one outcome per request, item i for request i
 * @param successCount   items with a result
 * @param errorCount     items with an error
 * @param scheduleCount  distinct schedules built (fewer than items when bonds repeat)
 * @param durationMillis wall-clock time of the batch
 */
public record BatchResult(List<BatchItemResult> items, int successCount, int errorCount, int scheduleCount,
        long durationMillis) {

    public BatchResult {
        items = List.copyOf(items);
    }

    static BatchResult of(List<BatchItemResult> items, int scheduleCount, long durationMillis) {
        int successes = (int) items.stream().filter(BatchItemResult::isSuccess).count();
        return new BatchResult(items, successes, items.size() - successes, scheduleCount, durationMillis);
    }
}
