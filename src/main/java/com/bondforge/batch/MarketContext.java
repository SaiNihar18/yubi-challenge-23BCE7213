package com.bondforge.batch;

import com.bondforge.calendar.CalendarRegistry;
import com.bondforge.curve.CurveSet;
import com.bondforge.domain.BondTerms;
import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import java.util.Map;

/**
 * The reference data a batch prices against: known bonds, holiday calendars and curves.
 *
 * <p>Immutable, so all pricing threads can read it at the same time without locks.
 *
 * @param bonds     known bonds by id
 * @param calendars holiday calendars by id
 * @param curves    all curves
 */
public record MarketContext(Map<String, BondTerms> bonds, CalendarRegistry calendars, CurveSet curves) {

    public MarketContext {
        bonds = Map.copyOf(bonds);
    }

    /** The bond of a request: inline terms if given, otherwise the known bond with that id. */
    public BondTerms bondFor(PricingRequest request) {
        if (request.bond() != null) {
            return request.bond();
        }
        BondTerms bond = request.bondId() == null ? null : bonds.get(request.bondId());
        if (bond == null) {
            throw new BondForgeException(ErrorCode.NOT_FOUND, "bond " + request.bondId() + " not found");
        }
        return bond;
    }
}
