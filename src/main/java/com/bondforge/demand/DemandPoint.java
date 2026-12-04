package com.bondforge.demand;

import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import java.math.BigDecimal;

/**
 * One observed bid: the quantity investors wanted at a price.
 *
 * <p>Both must be greater than 0, because the fit takes their logarithms.
 *
 * @param price    clean price per 100 face
 * @param quantity quantity demanded at that price, in any unit (the same for all points)
 */
public record DemandPoint(BigDecimal price, BigDecimal quantity) {

    public DemandPoint {
        requirePositive(price, "price");
        requirePositive(quantity, "quantity");
    }

    private static void requirePositive(BigDecimal value, String field) {
        if (value == null || value.signum() <= 0 || !Double.isFinite(value.doubleValue()) || value.doubleValue() == 0) {
            throw new BondForgeException(ErrorCode.INVALID_DEMAND_DATA, field + " must be a number greater than 0, got "
                    + (value == null ? "nothing" : value.toString()));
        }
    }
}
