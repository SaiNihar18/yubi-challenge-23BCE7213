package com.bondforge.testsupport;

import com.bondforge.calendar.CalendarRegistry;
import com.bondforge.calendar.HolidayCalendar;
import com.bondforge.calendar.HolidayListCalendar;
import com.bondforge.calendar.SettlementCalculator;
import com.bondforge.curve.CurveSet;
import com.bondforge.curve.YieldCurve;
import com.bondforge.demand.DemandSeries;
import com.bondforge.domain.BondTerms;
import com.bondforge.domain.PricingResult;
import com.bondforge.domain.Quote;
import com.bondforge.domain.Schedule;
import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import com.bondforge.marketdata.BondLoader;
import com.bondforge.marketdata.CurveLoader;
import com.bondforge.marketdata.DemandLoader;
import com.bondforge.marketdata.HolidayLoader;
import com.bondforge.marketdata.LoadResult;
import com.bondforge.marketdata.QuoteLoader;
import com.bondforge.schedule.ScheduleGenerator;
import java.nio.file.Path;
import java.time.LocalDate;

/**
 * Loads a data folder and prices one quote the way the evaluation run will (Phase 9 moves this
 * into main code).
 */
public final class MarketDataFixture {

    /** Everything loaded from one data folder. */
    public record Loaded(LoadResult<BondTerms> bonds, LoadResult<Quote> quotes, LoadResult<YieldCurve> curves,
            LoadResult<HolidayListCalendar> holidays, LoadResult<DemandSeries> demand) {
    }

    private MarketDataFixture() {
    }

    public static Loaded load(Path folder) {
        return new Loaded(
                BondLoader.load(folder.resolve("bonds.csv")),
                QuoteLoader.load(folder.resolve("quotes.csv")),
                CurveLoader.load(folder.resolve("curves.csv")),
                HolidayLoader.load(folder.resolve("holidays.csv")),
                DemandLoader.load(folder.resolve("demand.csv")));
    }

    /** Prices one quote. Any problem is thrown as a BondForgeException with its error code. */
    public static PricingResult price(Loaded data, Quote quote) {
        BondTerms bond = data.bonds().items().stream()
                .filter(b -> b.bondId().equals(quote.bondId()))
                .findFirst()
                .orElseThrow(() -> new BondForgeException(ErrorCode.NOT_FOUND, "bond " + quote.bondId() + " not found"));
        HolidayCalendar calendar = CalendarRegistry.of(data.holidays().items()).get(bond.calendarId());
        LocalDate settlement = SettlementCalculator.addBusinessDays(quote.tradeDate(), bond.settlementLagDays(), calendar);
        Schedule schedule = ScheduleGenerator.generate(bond, calendar);
        YieldCurve curve = quote.curveName() == null ? null
                : new CurveSet(data.curves().items()).forSettlement(quote.curveName(), settlement);
        return switch (quote.type()) {
            case YIELD -> Pricing.ENGINE.priceFromYield(schedule, settlement, quote.value().doubleValue(), curve);
            case CLEAN_PRICE -> Pricing.ENGINE.priceFromCleanPrice(schedule, settlement, quote.value(), curve);
        };
    }
}
