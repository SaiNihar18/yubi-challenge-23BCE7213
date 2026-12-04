package com.bondforge.service;

import com.bondforge.domain.BondTerms;
import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import com.bondforge.persistence.BondRepository;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Use cases for bonds.
 *
 * <p>Bond terms are immutable: storing the same terms again does nothing, and storing different
 * terms under an existing id is refused with CONFLICT. Otherwise an old price could no longer be
 * reproduced.
 */
@Service
public class BondService {

    public static final int MAX_LIST_LIMIT = 1_000;

    private final BondRepository bonds;

    public BondService(BondRepository bonds) {
        this.bonds = bonds;
    }

    /** Stores the bond. Returns true if it was new, false if exactly these terms already existed. */
    public boolean save(BondTerms bond) {
        if (bonds.insertIfAbsent(bond)) {
            return true;
        }
        BondTerms existing = get(bond.bondId());
        if (!existing.equals(bond)) {
            throw new BondForgeException(ErrorCode.CONFLICT,
                    "bond " + bond.bondId() + " already exists with different terms; bond terms cannot be changed");
        }
        return false;
    }

    public BondTerms get(String bondId) {
        return bonds.findById(bondId)
                .orElseThrow(() -> new BondForgeException(ErrorCode.NOT_FOUND, "bond " + bondId + " not found"));
    }

    public List<BondTerms> list(int limit) {
        if (limit < 1 || limit > MAX_LIST_LIMIT) {
            throw new IllegalArgumentException("limit must be from 1 to " + MAX_LIST_LIMIT);
        }
        return bonds.findAll(limit);
    }
}
