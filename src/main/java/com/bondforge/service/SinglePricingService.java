package com.bondforge.service;

import com.bondforge.batch.ItemPricer;
import com.bondforge.batch.MarketContext;
import com.bondforge.domain.BondTerms;
import com.bondforge.domain.PricingResult;
import com.bondforge.domain.Schedule;
import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import com.bondforge.pricing.PricingEngine;
import com.bondforge.schedule.ScheduleGenerator;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Prices one bond for the API. Nothing is written to the database (low latency); it reads only when
 * a stored bond or curve is named.
 */
@Service
public class SinglePricingService {

    private final PricingEngine engine;
    private final MarketLoader markets;

    public SinglePricingService(PricingEngine engine, MarketLoader markets) {
        this.engine = engine;
        this.markets = markets;
    }

    public PricingResult fromYield(BondRef ref, double yield) {
        ItemPricer.Prepared p = prepare(ref);
        return engine.priceFromYield(p.schedule(), p.settlement(), yield, p.curve());
    }

    public PricingResult fromCleanPrice(BondRef ref, BigDecimal cleanPrice) {
        ItemPricer.Prepared p = prepare(ref);
        return engine.priceFromCleanPrice(p.schedule(), p.settlement(), cleanPrice, p.curve());
    }

    /** Price off a stored curve plus a spread. {@code ref.curveName()} is required. */
    public PricingResult fromCurve(BondRef ref, double spread) {
        ItemPricer.Prepared p = prepare(ref);
        if (p.curve() == null) {
            throw new BondForgeException(ErrorCode.INVALID_REQUEST, "curveName is required");
        }
        return engine.priceFromCurve(p.schedule(), p.settlement(), p.curve(), spread);
    }

    /** The cash flow schedule of a stored bond, without a settlement date. */
    public Schedule scheduleOf(String bondId) {
        MarketContext market = markets.load(Set.of(bondId), Set.of());
        BondTerms bond = bondOf(new BondRef(bondId, null, null, null, null), market);
        return ScheduleGenerator.generate(bond, market.calendars().get(bond.calendarId()));
    }

    /** Bond terms for a reference: inline terms, or the stored bond. */
    private static BondTerms bondOf(BondRef ref, MarketContext market) {
        if (ref.bond() != null) {
            return ref.bond();
        }
        BondTerms bond = market.bonds().get(ref.bondId());
        if (bond == null) {
            throw new BondForgeException(ErrorCode.NOT_FOUND, "bond " + ref.bondId() + " not found");
        }
        return bond;
    }

    /** The bond's schedule and settlement date. Used by the cash flow and demand views too. */
    public ItemPricer.Prepared prepare(BondRef ref) {
        Set<String> bondIds = ref.bond() == null && ref.bondId() != null ? Set.of(ref.bondId()) : Set.of();
        Set<String> curveNames = ref.curveName() == null ? Set.of() : Set.of(ref.curveName());
        MarketContext market = markets.load(bondIds, curveNames);
        return ItemPricer.prepare(bondOf(ref, market), ref.tradeDate(), ref.settlementDate(), ref.curveName(),
                market, new HashMap<BondTerms, Schedule>());
    }
}
