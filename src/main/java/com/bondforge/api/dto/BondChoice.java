package com.bondforge.api.dto;

import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import com.bondforge.service.BondRef;
import java.time.LocalDate;

/**
 * The fields every pricing request shares: exactly one of {@code bondId} (a stored bond) or
 * {@code bond} (inline terms), and exactly one of {@code tradeDate} or {@code settlementDate}.
 */
public interface BondChoice {

    String bondId();

    BondDto bond();

    LocalDate tradeDate();

    LocalDate settlementDate();

    String curveName();

    /** Checks the two "exactly one" rules and converts to the service form. */
    default BondRef toRef() {
        if ((bondId() == null) == (bond() == null)) {
            throw invalid("give exactly one of bondId or bond");
        }
        if ((tradeDate() == null) == (settlementDate() == null)) {
            throw invalid("give exactly one of tradeDate or settlementDate");
        }
        return new BondRef(bondId(), bond() == null ? null : bond().toTerms(), tradeDate(), settlementDate(),
                curveName());
    }

    private static BondForgeException invalid(String message) {
        return new BondForgeException(ErrorCode.INVALID_REQUEST, message);
    }
}
