package com.bondforge.demand;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

/**
 * All demand observations for one bond.
 *
 * @param bondId    the bond the bids are for
 * @param points    the observed (price, quantity) pairs
 * @param issueSize quantity on offer, in the same unit as the bids; null when unknown
 */
public record DemandSeries(String bondId, List<DemandPoint> points, BigDecimal issueSize) {

    public DemandSeries {
        Objects.requireNonNull(bondId, "bondId");
        points = List.copyOf(points);
    }
}
