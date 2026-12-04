package com.bondforge.service;

import com.bondforge.batch.BatchItemResult;
import com.bondforge.batch.PricingRequest;
import com.bondforge.domain.CurveAnalysis;
import com.bondforge.domain.PricingMethod;
import com.bondforge.domain.PricingResult;
import com.bondforge.domain.QuoteType;
import com.bondforge.persistence.StoredResult;

/** Turns batch outcomes into database rows. */
final class ResultRows {

    private ResultRows() {
    }

    static StoredResult toRow(PricingRequest request, BatchItemResult item) {
        return item.isSuccess() ? success(request, item) : failure(request, item);
    }

    private static StoredResult success(PricingRequest request, BatchItemResult item) {
        PricingResult r = item.result();
        CurveAnalysis curve = r.curve();
        return new StoredResult(0, item.index(), item.requestId(), r.bondId(), r.settlementDate(), r.method(),
                curve == null ? null : curve.curveName(), curve == null ? null : curve.curveDate(),
                r.cleanPrice(), r.accruedInterest(), r.dirtyPrice(), r.yield(), r.macaulayDuration(),
                r.modifiedDuration(), r.convexity(), r.dv01(), r.yieldElasticity(),
                curve == null ? null : curve.curveDirtyPrice(), curve == null ? null : curve.zSpreadBps(),
                null, null, null);
    }

    private static StoredResult failure(PricingRequest request, BatchItemResult item) {
        String bondId = request.bond() != null ? request.bond().bondId() : request.bondId();
        PricingMethod method = request.type() == QuoteType.YIELD ? PricingMethod.FROM_YIELD : PricingMethod.FROM_PRICE;
        return new StoredResult(0, item.index(), item.requestId(), bondId, request.settlementDate(), method,
                null, null, null, null, null, null, null, null, null, null, null, null, null,
                item.errorCode().name(), item.errorMessage(), null);
    }
}
