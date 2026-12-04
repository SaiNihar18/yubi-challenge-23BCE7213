package com.bondforge.testsupport;

import com.bondforge.batch.MarketContext;
import com.bondforge.batch.PricingRequest;
import com.bondforge.calendar.CalendarRegistry;
import com.bondforge.calendar.HolidayListCalendar;
import com.bondforge.curve.CurveSet;
import com.bondforge.domain.BondTerms;
import com.bondforge.domain.QuoteType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Seeded random batches for concurrency and stress tests: a pool of random bonds and many
 * requests on them. Some requests fail on purpose (settlement after maturity, impossible prices),
 * so error handling is part of every run.
 */
public final class RandomRequests {

    private final MarketContext market;
    private final List<BondTerms> bonds;
    private final Random random;

    public RandomRequests(long seed, int bondCount) {
        RandomBonds generator = new RandomBonds(seed);
        HolidayListCalendar calendar = new HolidayListCalendar(RandomBonds.CALENDAR_ID, generator.randomHolidays());
        Map<String, BondTerms> byId = new LinkedHashMap<>();
        for (int i = 0; i < bondCount; i++) {
            BondTerms bond = generator.next(i).terms();
            byId.put(bond.bondId(), bond);
        }
        this.bonds = List.copyOf(byId.values());
        this.market = new MarketContext(byId, CalendarRegistry.of(List.of(calendar)), new CurveSet(List.of()));
        this.random = new Random(seed + 1);
    }

    public MarketContext market() {
        return market;
    }

    /** {@code count} requests; about 1 in 10 is a clean price, the rest yields. */
    public List<PricingRequest> next(int count) {
        List<PricingRequest> requests = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            BondTerms bond = bonds.get(random.nextInt(bonds.size()));
            long life = ChronoUnit.DAYS.between(bond.issueDate(), bond.maturityDate());
            LocalDate trade = bond.issueDate().plusDays((long) (random.nextDouble() * life));
            boolean price = random.nextInt(10) == 0;
            BigDecimal value = price
                    ? BigDecimal.valueOf(40 + random.nextInt(9000), 2)
                    : BigDecimal.valueOf(-100 + random.nextInt(2100), 4);
            requests.add(new PricingRequest("REQ-" + i, bond.bondId(), null, trade, null,
                    price ? QuoteType.CLEAN_PRICE : QuoteType.YIELD, value, null));
        }
        return requests;
    }
}
