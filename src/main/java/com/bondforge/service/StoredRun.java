package com.bondforge.service;

import com.bondforge.persistence.PricingRun;
import com.bondforge.persistence.StoredResult;
import java.util.List;

/**
 * A batch run as read from the database.
 *
 * @param run      the header
 * @param results  one row per item, in input order
 * @param replayed true if this run already existed for the idempotency key, so nothing was priced now
 */
public record StoredRun(PricingRun run, List<StoredResult> results, boolean replayed) {

    public StoredRun {
        results = List.copyOf(results);
    }
}
