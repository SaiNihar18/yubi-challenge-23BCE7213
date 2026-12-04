package com.bondforge.service;

import com.bondforge.batch.MarketContext;
import com.bondforge.calendar.CalendarRegistry;
import com.bondforge.curve.CurveSet;
import com.bondforge.domain.BondTerms;
import com.bondforge.persistence.BondRepository;
import com.bondforge.persistence.CurveRepository;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/**
 * Builds the market data for a pricing call: only the stored bonds and curves it mentions (one
 * query each), plus the holiday calendars. With no ids and no curve names the database is not
 * touched at all.
 */
@Service
public class MarketLoader {

    private final BondRepository bonds;
    private final CurveRepository curves;
    private final CalendarRegistry calendars;

    public MarketLoader(BondRepository bonds, CurveRepository curves, CalendarRegistry calendars) {
        this.bonds = bonds;
        this.curves = curves;
        this.calendars = calendars;
    }

    public MarketContext load(Set<String> bondIds, Set<String> curveNames) {
        Map<String, BondTerms> known = bonds.findByIds(bondIds).stream()
                .collect(Collectors.toMap(BondTerms::bondId, Function.identity()));
        return new MarketContext(known, calendars, new CurveSet(curves.findByNames(curveNames)));
    }
}
