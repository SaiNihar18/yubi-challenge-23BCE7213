package com.bondforge.demand;

import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import com.bondforge.numeric.Rounding;
import java.math.BigDecimal;
import java.util.List;

/**
 * Result of fitting {@code ln Q = a + b ln P} to demand observations.
 *
 * <p>{@code intercept} and {@code slope} keep full precision so that predictions are not made from
 * rounded numbers. Everything else is rounded for output.
 *
 * @param observations    number of points used
 * @param intercept       a, full precision
 * @param slope           b, full precision
 * @param elasticity      b rounded to 6 decimals: the point elasticity of demand
 * @param rSquared        share of the variation in ln Q explained by the fit, 6 decimals
 * @param classification  elastic, inelastic or unit elastic
 * @param arcElasticities midpoint elasticity between neighbouring prices, lowest price first
 * @param clearingPrice   price at which predicted demand equals the issue size, or null
 * @param warnings        things a reader should know before trusting the numbers; often empty
 */
public record ElasticityResult(
        int observations,
        double intercept,
        double slope,
        BigDecimal elasticity,
        BigDecimal rSquared,
        DemandClass classification,
        List<ArcElasticity> arcElasticities,
        BigDecimal clearingPrice,
        List<String> warnings) {

    public ElasticityResult {
        arcElasticities = List.copyOf(arcElasticities);
        warnings = List.copyOf(warnings);
    }

    /** Predicted quantity at a price: {@code Q = e^a x P^b}, computed as {@code exp(a + b ln P)}. */
    public BigDecimal predictedQuantity(BigDecimal price) {
        if (price == null || price.signum() <= 0) {
            throw new BondForgeException(ErrorCode.INVALID_DEMAND_DATA, "price must be greater than 0");
        }
        double quantity = StrictMath.exp(intercept + slope * StrictMath.log(price.doubleValue()));
        if (!Double.isFinite(quantity)) {
            throw new BondForgeException(ErrorCode.INVALID_DEMAND_DATA,
                    "predicted quantity at price " + price.toPlainString() + " is too large to represent");
        }
        return Rounding.quantity(quantity);
    }
}
