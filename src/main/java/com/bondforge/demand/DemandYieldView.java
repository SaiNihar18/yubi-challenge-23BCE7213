package com.bondforge.demand;

import com.bondforge.domain.Schedule;
import com.bondforge.pricing.PricingEngine;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

/**
 * Shows demand against yield: each observed price is turned into the yield of the bond at that
 * price. Investors think in yields, so this is often easier to read than prices.
 */
public final class DemandYieldView {

    private DemandYieldView() {
    }

    /** One point per observation, lowest price (highest yield) first. */
    public static List<YieldDemandPoint> of(PricingEngine engine, Schedule schedule, LocalDate settlement,
            List<DemandPoint> points) {
        return points.stream()
                .sorted(Comparator.comparing(DemandPoint::price).thenComparing(DemandPoint::quantity))
                .map(point -> new YieldDemandPoint(point.price(),
                        engine.priceFromCleanPrice(schedule, settlement, point.price()).yield(), point.quantity()))
                .toList();
    }
}
