package com.bondforge.service;

import com.bondforge.curve.YieldCurve;
import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import com.bondforge.persistence.CurveRepository;
import java.time.LocalDate;
import org.springframework.stereotype.Service;

/**
 * Use cases for zero curves. Like bonds, a stored curve is never changed: the same name and date
 * with different points is CONFLICT, so a past result can always be reproduced. A curve is
 * validated when it is built ({@link YieldCurve}), before it reaches this class.
 */
@Service
public class CurveService {

    private final CurveRepository curves;

    public CurveService(CurveRepository curves) {
        this.curves = curves;
    }

    /** Stores the curve. Returns true if it was new, false if exactly this curve already existed. */
    public boolean save(YieldCurve curve) {
        if (curves.insertIfAbsent(curve)) {
            return true;
        }
        YieldCurve existing = get(curve.name(), curve.curveDate());
        if (!existing.equals(curve)) {
            throw new BondForgeException(ErrorCode.CONFLICT, "curve " + curve.name() + " dated " + curve.curveDate()
                    + " already exists with different points; stored curves cannot be changed");
        }
        return false;
    }

    /** The curve of that name and date, or the latest one when {@code date} is null. */
    public YieldCurve get(String name, LocalDate date) {
        return (date == null ? curves.findLatest(name) : curves.findByNameAndDate(name, date))
                .orElseThrow(() -> new BondForgeException(ErrorCode.NOT_FOUND,
                        "curve " + name + (date == null ? "" : " dated " + date) + " not found"));
    }
}
