package com.bondforge.pricing;

import com.bondforge.domain.PricingMethod;
import com.bondforge.domain.PricingResult;
import com.bondforge.domain.Schedule;
import com.bondforge.numeric.BracketedNewtonSolver;
import com.bondforge.numeric.Rounding;
import com.bondforge.numeric.SolverResult;
import com.bondforge.risk.RiskCalculator;
import com.bondforge.risk.RiskMeasures;
import com.bondforge.schedule.TimedCashFlows;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Front door of the pricing math: price from yield, or yield from clean price.
 *
 * <p>It combines accrued interest, the price formula, the yield solver and the risk measures, then
 * rounds the result once at the end. It holds only immutable settings, so one instance can serve
 * every thread.
 *
 * <p>Consistency rule: dirty price and accrued interest are rounded first, and the third value is
 * derived from them, so {@code dirty = clean + accrued} holds exactly in every result.
 */
public final class PricingEngine {

    private final PricingConfig config;
    private final YieldSolver yieldSolver;

    public PricingEngine(PricingConfig config) {
        this.config = Objects.requireNonNull(config, "config");
        this.yieldSolver = new YieldSolver(config.minYield(), config.maxYield(), new BracketedNewtonSolver());
    }

    public PricingConfig config() {
        return config;
    }

    /** Prices a bond at a given yield (decimal, compounded at the coupon frequency). */
    public PricingResult priceFromYield(Schedule schedule, LocalDate settlement, double yield) {
        BigDecimal accrued = AccruedInterestCalculator.accruedPer100(schedule, settlement);
        TimedCashFlows flows = TimedCashFlows.of(schedule, settlement);
        RiskMeasures risk = RiskCalculator.calculate(flows, yield);

        BigDecimal exactDirty = new BigDecimal(risk.dirtyPrice());
        BigDecimal dirty = Rounding.price(exactDirty);
        BigDecimal roundedAccrued = Rounding.price(accrued);
        Prices prices = new Prices(dirty.subtract(roundedAccrued), roundedAccrued, dirty, accrued, exactDirty);
        return result(schedule, settlement, PricingMethod.FROM_YIELD, prices, yield, risk, 0);
    }

    /** Finds the yield of a bond from its clean price, then reports risk at that yield. */
    public PricingResult priceFromCleanPrice(Schedule schedule, LocalDate settlement, BigDecimal cleanPrice) {
        BigDecimal accrued = AccruedInterestCalculator.accruedPer100(schedule, settlement);
        TimedCashFlows flows = TimedCashFlows.of(schedule, settlement);
        double start = YieldSolver.startingYield(schedule.terms());
        SolverResult solution = yieldSolver.solve(flows, cleanPrice, accrued, start);
        RiskMeasures risk = RiskCalculator.calculate(flows, solution.root());

        BigDecimal clean = Rounding.price(cleanPrice);
        BigDecimal roundedAccrued = Rounding.price(accrued);
        Prices prices = new Prices(clean, roundedAccrued, clean.add(roundedAccrued), accrued, cleanPrice.add(accrued));
        return result(schedule, settlement, PricingMethod.FROM_PRICE, prices, solution.root(), risk,
                solution.iterations());
    }

    /**
     * The rounded per-100 prices, kept together so the consistency rule is easy to see, plus the
     * full-precision accrued and dirty prices. Amounts for the real face value are scaled from the
     * full-precision values: scaling a rounded per-100 price by a large face would multiply its
     * rounding error.
     */
    private record Prices(BigDecimal clean, BigDecimal accrued, BigDecimal dirty,
            BigDecimal exactAccrued, BigDecimal exactDirty) {
    }

    private PricingResult result(Schedule schedule, LocalDate settlement, PricingMethod method, Prices prices,
            double yield, RiskMeasures risk, int iterations) {
        return new PricingResult(
                schedule.terms().bondId(),
                settlement,
                method,
                prices.clean(),
                prices.accrued(),
                prices.dirty(),
                Rounding.price(schedule.forFace(prices.exactAccrued())),
                Rounding.price(schedule.forFace(prices.exactDirty())),
                Rounding.yield(yield),
                Rounding.risk(risk.macaulayDuration()),
                Rounding.risk(risk.modifiedDuration()),
                Rounding.risk(risk.convexity()),
                Rounding.dv01(risk.dv01()),
                Rounding.risk(risk.yieldElasticity()),
                iterations,
                config.engineVersion());
    }
}
