package com.bondforge.demand;

import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import com.bondforge.numeric.Rounding;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Measures how investor demand for a bond reacts to its price.
 *
 * <p><b>Log-log regression</b> (ordinary least squares) with {@code x = ln P} and {@code y = ln Q}:
 * <pre>
 * b = sum (x - xbar)(y - ybar) / sum (x - xbar)^2      (the elasticity)
 * a = ybar - b x xbar
 * R^2 = 1 - sum (y - a - b x)^2 / sum (y - ybar)^2
 * </pre>
 * In this model b is the same at every price: a 1% higher price changes demand by about b percent.
 *
 * <p><b>Arc elasticity</b> between neighbouring prices:
 * {@code ((Q2 - Q1) / ((Q1 + Q2) / 2)) / ((P2 - P1) / ((P1 + P2) / 2))}.
 *
 * <p><b>Clearing price</b> for an issue of size S: the P with {@code e^a x P^b = S}, that is
 * {@code P* = exp((ln S - a) / b)}.
 *
 * <p>Points are sorted before use, so the order of the input never changes the result.
 */
public final class ElasticityCalculator {

    public static final int MIN_POINTS = 3;

    private static final Comparator<DemandPoint> BY_PRICE_THEN_QUANTITY =
            Comparator.comparing(DemandPoint::price).thenComparing(DemandPoint::quantity);

    private ElasticityCalculator() {
    }

    /** The fitted line, at full precision. */
    private record Fit(double intercept, double slope, double rSquared) {
    }

    /**
     * @param points    at least 3 observations with at least 2 different prices
     * @param issueSize quantity on offer for the clearing price, or null
     * @throws BondForgeException with INVALID_DEMAND_DATA when the data cannot support a fit
     */
    public static ElasticityResult calculate(List<DemandPoint> points, BigDecimal issueSize) {
        checkInput(points, issueSize);
        List<DemandPoint> sorted = points.stream().sorted(BY_PRICE_THEN_QUANTITY).toList();
        Fit fit = fit(sorted);
        BigDecimal elasticity = Rounding.risk(fit.slope());

        List<String> warnings = new ArrayList<>();
        if (elasticity.signum() > 0) {
            warnings.add("demand rises with price, which is unusual: a higher price means a lower yield");
        }
        BigDecimal clearingPrice = issueSize == null ? null : clearingPrice(fit, issueSize, sorted, warnings);
        return new ElasticityResult(sorted.size(), fit.intercept(), fit.slope(), elasticity,
                Rounding.risk(fit.rSquared()), classify(elasticity), arcElasticities(sorted), clearingPrice, warnings);
    }

    private static void checkInput(List<DemandPoint> points, BigDecimal issueSize) {
        if (points == null || points.size() < MIN_POINTS) {
            throw invalid("at least " + MIN_POINTS + " demand points are needed");
        }
        double firstPrice = points.get(0).price().doubleValue();
        boolean pricesDiffer = points.stream().anyMatch(p -> p.price().doubleValue() != firstPrice);
        if (!pricesDiffer) {
            throw invalid("at least 2 different prices are needed");
        }
        if (issueSize != null && issueSize.signum() <= 0) {
            throw invalid("issue size must be greater than 0, got " + issueSize.toPlainString());
        }
    }

    private static Fit fit(List<DemandPoint> points) {
        int n = points.size();
        double[] x = new double[n];
        double[] y = new double[n];
        double xMean = 0;
        double yMean = 0;
        for (int i = 0; i < n; i++) {
            x[i] = StrictMath.log(points.get(i).price().doubleValue());
            y[i] = StrictMath.log(points.get(i).quantity().doubleValue());
            xMean += x[i] / n;
            yMean += y[i] / n;
        }
        // Same quantity everywhere: a flat line. Handled apart to avoid dividing rounding noise by rounding noise.
        if (points.stream().allMatch(p -> p.quantity().compareTo(points.get(0).quantity()) == 0)) {
            return new Fit(y[0], 0, 1);
        }
        double sxx = 0;
        double sxy = 0;
        double syy = 0;
        for (int i = 0; i < n; i++) {
            sxx += (x[i] - xMean) * (x[i] - xMean);
            sxy += (x[i] - xMean) * (y[i] - yMean);
            syy += (y[i] - yMean) * (y[i] - yMean);
        }
        if (!(sxx > 0)) {
            throw invalid("the prices are too close together to fit a line");
        }
        double slope = sxy / sxx;
        double intercept = yMean - slope * xMean;
        return new Fit(intercept, slope, rSquared(x, y, intercept, slope, syy));
    }

    private static double rSquared(double[] x, double[] y, double intercept, double slope, double totalSquares) {
        double residualSquares = 0;
        for (int i = 0; i < x.length; i++) {
            double residual = y[i] - (intercept + slope * x[i]);
            residualSquares += residual * residual;
        }
        return totalSquares > 0 ? 1 - residualSquares / totalSquares : 1;
    }

    private static DemandClass classify(BigDecimal elasticity) {
        int comparison = elasticity.abs().compareTo(BigDecimal.ONE);
        if (comparison > 0) {
            return DemandClass.ELASTIC;
        }
        return comparison < 0 ? DemandClass.INELASTIC : DemandClass.UNIT_ELASTIC;
    }

    /**
     * Midpoint elasticity between neighbouring prices. Bids at the same price are averaged first.
     * "Same price" means the same double, because the formula is computed in double: two prices
     * that differ only beyond double precision would otherwise give a division by zero.
     */
    private static List<ArcElasticity> arcElasticities(List<DemandPoint> sorted) {
        Map<BigDecimal, List<BigDecimal>> quantitiesByPrice =
                new TreeMap<>(Comparator.comparingDouble(BigDecimal::doubleValue));
        for (DemandPoint point : sorted) {
            quantitiesByPrice.computeIfAbsent(point.price(), key -> new ArrayList<>()).add(point.quantity());
        }
        List<ArcElasticity> arcs = new ArrayList<>();
        BigDecimal previousPrice = null;
        double previousQuantity = 0;
        for (Map.Entry<BigDecimal, List<BigDecimal>> entry : quantitiesByPrice.entrySet()) {
            BigDecimal price = entry.getKey();
            double quantity = average(entry.getValue());
            if (previousPrice != null) {
                double p1 = previousPrice.doubleValue();
                double p2 = price.doubleValue();
                double quantityChange = (quantity - previousQuantity) / ((previousQuantity + quantity) / 2);
                double priceChange = (p2 - p1) / ((p1 + p2) / 2);
                arcs.add(new ArcElasticity(previousPrice, price, Rounding.risk(quantityChange / priceChange)));
            }
            previousPrice = price;
            previousQuantity = quantity;
        }
        return arcs;
    }

    private static double average(List<BigDecimal> values) {
        BigDecimal sum = values.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return sum.divide(BigDecimal.valueOf(values.size()), MathContext.DECIMAL128).doubleValue();
    }

    private static BigDecimal clearingPrice(Fit fit, BigDecimal issueSize, List<DemandPoint> sorted,
            List<String> warnings) {
        if (fit.slope() == 0) {
            warnings.add("no clearing price: demand does not change with price");
            return null;
        }
        double price = StrictMath.exp((StrictMath.log(issueSize.doubleValue()) - fit.intercept()) / fit.slope());
        if (!Double.isFinite(price) || price <= 0) {
            warnings.add("no clearing price: the fitted demand never reaches the issue size at a usable price");
            return null;
        }
        BigDecimal rounded = Rounding.price(price);
        BigDecimal lowest = sorted.get(0).price();
        BigDecimal highest = sorted.get(sorted.size() - 1).price();
        if (rounded.compareTo(lowest) < 0 || rounded.compareTo(highest) > 0) {
            warnings.add("clearing price is outside the observed prices " + lowest.toPlainString() + " to "
                    + highest.toPlainString() + ", so it is an extrapolation");
        }
        return rounded;
    }

    private static BondForgeException invalid(String message) {
        return new BondForgeException(ErrorCode.INVALID_DEMAND_DATA, message);
    }
}
