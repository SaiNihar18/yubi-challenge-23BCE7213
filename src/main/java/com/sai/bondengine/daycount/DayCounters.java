package com.sai.bondengine.daycount;

import com.sai.bondengine.domain.DayCountConvention;
import java.util.Objects;

/**
 * Factory that returns the {@link DayCounter} for a convention.
 *
 * <p>Day counters have no state, so one shared instance per convention is enough. The switch has
 * no default branch: if a new convention is added to the enum, this class stops compiling until it
 * is handled.
 */
public final class DayCounters {

    private static final DayCounter THIRTY_360_BOND_BASIS = new Thirty360BondBasis();
    private static final DayCounter THIRTY_E_360 = new ThirtyE360();
    private static final DayCounter ACT_360 = new Actual360();
    private static final DayCounter ACT_365_FIXED = new Actual365Fixed();
    private static final DayCounter ACT_ACT_ICMA = new ActualActualIcma();
    private static final DayCounter ACT_ACT_ISDA = new ActualActualIsda();

    private DayCounters() {
    }

    public static DayCounter of(DayCountConvention convention) {
        Objects.requireNonNull(convention, "convention");
        return switch (convention) {
            case THIRTY_360_BOND_BASIS -> THIRTY_360_BOND_BASIS;
            case THIRTY_E_360 -> THIRTY_E_360;
            case ACT_360 -> ACT_360;
            case ACT_365_FIXED -> ACT_365_FIXED;
            case ACT_ACT_ICMA -> ACT_ACT_ICMA;
            case ACT_ACT_ISDA -> ACT_ACT_ISDA;
        };
    }
}
