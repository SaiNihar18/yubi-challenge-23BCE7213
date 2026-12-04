package com.bondforge.curve;

import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import java.time.LocalDate;
import java.util.List;

/**
 * All loaded curves, possibly several dates per name. Picks the right one for a settlement date.
 *
 * <p>Rule: the latest curve with that name dated on or before settlement. Using a curve dated after
 * settlement would mean pricing with data from the future, so it is never picked. Its age is then
 * checked by {@link CurveValidator#checkFresh}.
 *
 * @param curves the curves, in any order
 */
public record CurveSet(List<YieldCurve> curves) {

    public CurveSet {
        curves = List.copyOf(curves);
    }

    /**
     * The curve to use.
     *
     * @throws BondForgeException NOT_FOUND if no curve has that name, STALE_CURVE if every curve with
     *                            that name is dated after settlement
     */
    public YieldCurve forSettlement(String name, LocalDate settlement) {
        YieldCurve best = null;
        boolean nameExists = false;
        for (YieldCurve curve : curves) {
            if (!curve.name().equals(name)) {
                continue;
            }
            nameExists = true;
            boolean usable = !curve.curveDate().isAfter(settlement);
            if (usable && (best == null || curve.curveDate().isAfter(best.curveDate()))) {
                best = curve;
            }
        }
        if (!nameExists) {
            throw new BondForgeException(ErrorCode.NOT_FOUND, "curve " + name + " not found");
        }
        if (best == null) {
            throw new BondForgeException(ErrorCode.STALE_CURVE,
                    "every curve named " + name + " is dated after settlement " + settlement);
        }
        return best;
    }
}
