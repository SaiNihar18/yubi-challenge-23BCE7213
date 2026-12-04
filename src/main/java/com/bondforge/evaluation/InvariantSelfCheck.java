package com.bondforge.evaluation;

import com.bondforge.domain.CashFlow;
import com.bondforge.domain.PricingResult;
import com.bondforge.domain.Schedule;
import com.bondforge.error.BondForgeException;
import com.bondforge.numeric.BracketedNewtonSolver;
import com.bondforge.numeric.Rounding;
import com.bondforge.pricing.AccruedInterestCalculator;
import com.bondforge.pricing.PricingConfig;
import com.bondforge.pricing.YieldSolver;
import com.bondforge.schedule.TimedCashFlows;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Checks every evaluated result against rules that must always hold, so a wrong number cannot pass
 * silently on new data.
 *
 * <ol>
 *   <li>Dirty price = clean price + accrued interest, exactly.</li>
 *   <li>The dirty price is positive.</li>
 *   <li>Accrued interest is not negative, and in a regular period at most one coupon.</li>
 *   <li>The price falls when the yield rises by 1 basis point.</li>
 *   <li>Yield to price to yield comes back within 1e-10 (inside the solver's yield range).</li>
 * </ol>
 *
 * <p>Rules 4 and 5 do not apply when the price cannot depend on the yield (DECISIONS D49). NaN and
 * infinity cannot appear: {@link Rounding} refuses them before a result is built.
 */
public final class InvariantSelfCheck {

    private static final double ONE_BASIS_POINT = 0.0001;
    private static final double ROUND_TRIP_TOLERANCE = 1e-10;

    private final PricingConfig config;
    private final YieldSolver solver;

    public InvariantSelfCheck(PricingConfig config) {
        this.config = config;
        this.solver = new YieldSolver(config.minYield(), config.maxYield(), new BracketedNewtonSolver());
    }

    public List<InvariantViolation> check(String quoteId, PricingResult result, Schedule schedule) {
        List<InvariantViolation> violations = new ArrayList<>();
        checkPrices(quoteId, result, violations);
        checkAccrued(quoteId, result, schedule, violations);
        checkYield(quoteId, result, schedule, violations);
        return violations;
    }

    private static void checkPrices(String quoteId, PricingResult r, List<InvariantViolation> violations) {
        if (r.dirtyPrice().compareTo(r.cleanPrice().add(r.accruedInterest())) != 0) {
            violations.add(new InvariantViolation(quoteId, "dirty = clean + accrued",
                    r.dirtyPrice() + " != " + r.cleanPrice() + " + " + r.accruedInterest()));
        }
        if (r.dirtyPrice().signum() <= 0) {
            violations.add(new InvariantViolation(quoteId, "positive price", "dirty price " + r.dirtyPrice()));
        }
    }

    private static void checkAccrued(String quoteId, PricingResult r, Schedule schedule,
            List<InvariantViolation> violations) {
        CashFlow current = schedule.currentPeriod(r.settlementDate());
        boolean negative = r.accruedInterest().signum() < 0;
        boolean overCoupon = !current.stub() && r.accruedInterest().compareTo(Rounding.price(current.coupon())) > 0;
        if (negative || overCoupon) {
            violations.add(new InvariantViolation(quoteId, "accrued between 0 and one coupon",
                    "accrued " + r.accruedInterest() + ", coupon " + Rounding.price(current.coupon())));
        }
    }

    private void checkYield(String quoteId, PricingResult r, Schedule schedule, List<InvariantViolation> violations) {
        TimedCashFlows flows = TimedCashFlows.of(schedule, r.settlementDate());
        double y = r.yield().doubleValue();
        if (!flows.dependsOnYield() || y <= -flows.frequency()) {
            return;
        }
        double price = flows.dirtyPrice(y);
        if (!(flows.dirtyPrice(y + ONE_BASIS_POINT) < price)) {
            violations.add(new InvariantViolation(quoteId, "price falls when yield rises", "yield " + y));
        }
        BigDecimal accrued = AccruedInterestCalculator.accruedPer100(schedule, r.settlementDate());
        BigDecimal clean = new BigDecimal(price).subtract(accrued);
        if (y > config.minYield() && y < config.maxYield() && clean.signum() > 0) {
            checkRoundTrip(quoteId, flows, clean, accrued, y, schedule, violations);
        }
    }

    private void checkRoundTrip(String quoteId, TimedCashFlows flows, BigDecimal clean, BigDecimal accrued, double y,
            Schedule schedule, List<InvariantViolation> violations) {
        try {
            double solved = solver.solve(flows, clean, accrued, YieldSolver.startingYield(schedule.terms())).root();
            if (StrictMath.abs(solved - y) > ROUND_TRIP_TOLERANCE) {
                violations.add(new InvariantViolation(quoteId, "yield round trip", y + " came back as " + solved));
            }
        } catch (BondForgeException e) {
            violations.add(new InvariantViolation(quoteId, "yield round trip", e.getMessage()));
        }
    }
}
