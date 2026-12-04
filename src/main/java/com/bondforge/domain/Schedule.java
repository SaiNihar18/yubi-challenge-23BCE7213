package com.bondforge.domain;

import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * The full list of coupon periods of a bond, from issue to maturity, in date order.
 *
 * <p>It is immutable, so one schedule can be shared by many threads and reused for every quote on
 * the same bond.
 *
 * <p>Settlement rules used by the helpers:
 * <ul>
 *   <li>The current period is the one with {@code accrualStart <= settlement < accrualEnd}.</li>
 *   <li>Settlement on a coupon date belongs to the next period. That coupon goes to the seller.</li>
 *   <li>Settlement before issue, or on or after maturity, is rejected with INVALID_SETTLEMENT.</li>
 * </ul>
 *
 * @param terms     the bond the schedule was built from
 * @param cashFlows the periods in date order, at least one
 */
public record Schedule(BondTerms terms, List<CashFlow> cashFlows) {

    public Schedule {
        Objects.requireNonNull(terms, "terms");
        cashFlows = List.copyOf(cashFlows);
        if (cashFlows.isEmpty()) {
            throw new IllegalArgumentException("a schedule needs at least one cash flow");
        }
    }

    /** The period that contains the settlement date. */
    public CashFlow currentPeriod(LocalDate settlement) {
        return cashFlows.get(firstRemainingIndex(settlement));
    }

    /** All periods whose coupon is paid to the buyer: those with {@code accrualEnd > settlement}. */
    public List<CashFlow> remainingCashFlows(LocalDate settlement) {
        return cashFlows.subList(firstRemainingIndex(settlement), cashFlows.size());
    }

    /** Converts an amount per 100 face into an amount for the bond's real face value. */
    public BigDecimal forFace(BigDecimal amountPer100) {
        return amountPer100.multiply(terms.faceValue()).movePointLeft(2);
    }

    /**
     * Index of the first period with {@code accrualEnd > settlement}, found by binary search.
     * Accrual end dates are strictly increasing, so the search is valid.
     */
    private int firstRemainingIndex(LocalDate settlement) {
        checkSettlement(settlement);
        int low = 0;
        int high = cashFlows.size() - 1;
        while (low < high) {
            int middle = (low + high) / 2;
            if (cashFlows.get(middle).accrualEnd().isAfter(settlement)) {
                high = middle;
            } else {
                low = middle + 1;
            }
        }
        return low;
    }

    private void checkSettlement(LocalDate settlement) {
        if (settlement == null) {
            throw new BondForgeException(ErrorCode.INVALID_SETTLEMENT, "settlement date is required");
        }
        if (settlement.isBefore(terms.issueDate())) {
            throw new BondForgeException(ErrorCode.INVALID_SETTLEMENT,
                    "settlement " + settlement + " is before issue date " + terms.issueDate());
        }
        if (!settlement.isBefore(terms.maturityDate())) {
            throw new BondForgeException(ErrorCode.INVALID_SETTLEMENT,
                    "settlement " + settlement + " must be before maturity date " + terms.maturityDate());
        }
    }
}
