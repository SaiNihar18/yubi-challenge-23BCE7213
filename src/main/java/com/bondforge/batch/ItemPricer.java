package com.bondforge.batch;

import com.bondforge.calendar.HolidayCalendar;
import com.bondforge.calendar.SettlementCalculator;
import com.bondforge.curve.YieldCurve;
import com.bondforge.domain.BondTerms;
import com.bondforge.domain.PricingResult;
import com.bondforge.domain.Schedule;
import com.bondforge.pricing.PricingEngine;
import com.bondforge.schedule.ScheduleGenerator;
import java.time.LocalDate;
import java.util.Map;

/**
 * Prices one request against market data: find the bond, its calendar and settlement date, build
 * (or reuse) its schedule, pick the curve, then call the engine.
 *
 * <p>Both the batch and the single-price API use this one class, so they cannot disagree.
 */
public final class ItemPricer {

    private ItemPricer() {
    }

    /** Everything needed to call the engine. {@code curve} is null when none was asked for. */
    public record Prepared(Schedule schedule, LocalDate settlement, YieldCurve curve) {
    }

    /**
     * @param settlementDate explicit settlement date, or null for trade date plus the bond's lag
     * @param schedules      cache of schedules by bond; use a fresh map when there is nothing to reuse
     */
    public static Prepared prepare(BondTerms bond, LocalDate tradeDate, LocalDate settlementDate, String curveName,
            MarketContext market, Map<BondTerms, Schedule> schedules) {
        HolidayCalendar calendar = market.calendars().get(bond.calendarId());
        LocalDate settlement = settlementDate != null ? settlementDate
                : SettlementCalculator.addBusinessDays(tradeDate, bond.settlementLagDays(), calendar);
        Schedule schedule = schedules.computeIfAbsent(bond, terms -> ScheduleGenerator.generate(terms, calendar));
        YieldCurve curve = curveName == null ? null : market.curves().forSettlement(curveName, settlement);
        return new Prepared(schedule, settlement, curve);
    }

    public static PricingResult price(PricingEngine engine, PricingRequest request, MarketContext market,
            Map<BondTerms, Schedule> schedules) {
        Prepared p = prepare(market.bondFor(request), request.tradeDate(), request.settlementDate(),
                request.curveName(), market, schedules);
        return switch (request.type()) {
            case YIELD -> engine.priceFromYield(p.schedule(), p.settlement(), request.value().doubleValue(), p.curve());
            case CLEAN_PRICE -> engine.priceFromCleanPrice(p.schedule(), p.settlement(), request.value(), p.curve());
        };
    }
}
