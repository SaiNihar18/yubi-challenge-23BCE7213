package com.bondforge.pricing;

import com.bondforge.curve.CurvePricer;
import com.bondforge.curve.CurveValidator;
import com.bondforge.curve.YieldCurve;
import com.bondforge.curve.ZSpreadSolver;
import com.bondforge.domain.CurveAnalysis;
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
 * Front door of the pricing math: price from a yield, yield from a clean price, or price from a
 * zero curve.
 *
 * <p>It combines accrued interest, the price formula, the yield solver, the risk measures and the
 * curve, then rounds the result once at the end. It holds only immutable settings, so one instance
 * can serve every thread.
 *
 * <p>When a curve is given with a yield or a price, the result also carries the curve price and the
 * z-spread that matches the result's dirty price. A stale or future-dated curve is rejected.
 *
 * <p>Consistency rule: two of clean, accrued and dirty are rounded first and the third is derived
 * from them, so {@code dirty = clean + accrued} holds exactly in every result.
 */
public final class PricingEngine {

    private static final double BASIS_POINTS = 10_000;

    private final PricingConfig config;
    private final YieldSolver yieldSolver;
    private final ZSpreadSolver zSpreadSolver;

    public PricingEngine(PricingConfig config) {
        this.config = Objects.requireNonNull(config, "config");
        BracketedNewtonSolver solver = new BracketedNewtonSolver();
        this.yieldSolver = new YieldSolver(config.minYield(), config.maxYield(), solver);
        this.zSpreadSolver = new ZSpreadSolver(solver);
    }

    public PricingConfig config() {
        return config;
    }

    /** Prices a bond at a given yield (decimal, compounded at the coupon frequency). */
    public PricingResult priceFromYield(Schedule schedule, LocalDate settlement, double yield) {
        return priceFromYield(schedule, settlement, yield, null);
    }

    /** Same as {@link #priceFromYield(Schedule, LocalDate, double)}, compared with a curve if not null. */
    public PricingResult priceFromYield(Schedule schedule, LocalDate settlement, double yield, YieldCurve curve) {
        BigDecimal accrued = AccruedInterestCalculator.accruedPer100(schedule, settlement);
        TimedCashFlows flows = TimedCashFlows.of(schedule, settlement);
        RiskMeasures risk = RiskCalculator.calculate(flows, yield);

        Prices prices = fromDirty(new BigDecimal(risk.dirtyPrice()), accrued);
        CurveAnalysis analysis = compareWithCurve(schedule, settlement, curve, risk.dirtyPrice());
        return result(schedule, settlement, PricingMethod.FROM_YIELD, prices, yield, risk, 0, analysis);
    }

    /** Finds the yield of a bond from its clean price, then reports risk at that yield. */
    public PricingResult priceFromCleanPrice(Schedule schedule, LocalDate settlement, BigDecimal cleanPrice) {
        return priceFromCleanPrice(schedule, settlement, cleanPrice, null);
    }

    /** Same as {@link #priceFromCleanPrice(Schedule, LocalDate, BigDecimal)}, compared with a curve if not null. */
    public PricingResult priceFromCleanPrice(Schedule schedule, LocalDate settlement, BigDecimal cleanPrice,
            YieldCurve curve) {
        BigDecimal accrued = AccruedInterestCalculator.accruedPer100(schedule, settlement);
        TimedCashFlows flows = TimedCashFlows.of(schedule, settlement);
        double start = YieldSolver.startingYield(schedule.terms());
        SolverResult solution = yieldSolver.solve(flows, cleanPrice, accrued, start);
        RiskMeasures risk = RiskCalculator.calculate(flows, solution.root());

        BigDecimal clean = Rounding.price(cleanPrice);
        BigDecimal roundedAccrued = Rounding.price(accrued);
        BigDecimal exactDirty = cleanPrice.add(accrued);
        Prices prices = new Prices(clean, roundedAccrued, clean.add(roundedAccrued), accrued, exactDirty);
        CurveAnalysis analysis = compareWithCurve(schedule, settlement, curve, exactDirty.doubleValue());
        return result(schedule, settlement, PricingMethod.FROM_PRICE, prices, solution.root(), risk,
                solution.iterations(), analysis);
    }

    /**
     * Prices a bond off a zero curve plus a constant spread (decimal, 0.01 = 100 bps). Also reports
     * the yield implied by that price and the risk at that yield.
     */
    public PricingResult priceFromCurve(Schedule schedule, LocalDate settlement, YieldCurve curve, double spread) {
        Objects.requireNonNull(curve, "curve");
        CurveValidator.checkFresh(curve, settlement, config.maxCurveAgeDays());
        CurvePricer pricer = CurvePricer.of(schedule, settlement, curve);
        BigDecimal exactDirty = new BigDecimal(pricer.dirtyPrice(spread));

        BigDecimal accrued = AccruedInterestCalculator.accruedPer100(schedule, settlement);
        TimedCashFlows flows = TimedCashFlows.of(schedule, settlement);
        double start = YieldSolver.startingYield(schedule.terms());
        SolverResult implied = yieldSolver.solve(flows, exactDirty.subtract(accrued), accrued, start);
        RiskMeasures risk = RiskCalculator.calculate(flows, implied.root());

        CurveAnalysis analysis = new CurveAnalysis(curve.name(), curve.curveDate(),
                Rounding.price(pricer.dirtyPrice(0)), Rounding.spreadBps(spread * BASIS_POINTS));
        return result(schedule, settlement, PricingMethod.FROM_CURVE, fromDirty(exactDirty, accrued),
                implied.root(), risk, implied.iterations(), analysis);
    }

    /** Curve price at zero spread, and the z-spread that gives {@code marketDirty}. Null without a curve. */
    private CurveAnalysis compareWithCurve(Schedule schedule, LocalDate settlement, YieldCurve curve, double marketDirty) {
        if (curve == null) {
            return null;
        }
        CurveValidator.checkFresh(curve, settlement, config.maxCurveAgeDays());
        CurvePricer pricer = CurvePricer.of(schedule, settlement, curve);
        double zSpread = zSpreadSolver.solve(pricer, marketDirty).root();
        return new CurveAnalysis(curve.name(), curve.curveDate(), Rounding.price(pricer.dirtyPrice(0)),
                Rounding.spreadBps(zSpread * BASIS_POINTS));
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

    /** Rounds dirty and accrued, then {@code clean = dirty - accrued}. */
    private static Prices fromDirty(BigDecimal exactDirty, BigDecimal accrued) {
        BigDecimal dirty = Rounding.price(exactDirty);
        BigDecimal roundedAccrued = Rounding.price(accrued);
        return new Prices(dirty.subtract(roundedAccrued), roundedAccrued, dirty, accrued, exactDirty);
    }

    private PricingResult result(Schedule schedule, LocalDate settlement, PricingMethod method, Prices prices,
            double yield, RiskMeasures risk, int iterations, CurveAnalysis curve) {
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
                curve,
                config.engineVersion());
    }
}
