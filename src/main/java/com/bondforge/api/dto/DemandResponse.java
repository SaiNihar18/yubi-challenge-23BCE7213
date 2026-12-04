package com.bondforge.api.dto;

import com.bondforge.demand.ArcElasticity;
import com.bondforge.demand.DemandClass;
import com.bondforge.demand.ElasticityResult;
import com.bondforge.demand.YieldDemandPoint;
import java.math.BigDecimal;
import java.util.List;

/** The elasticity analysis. Fields that were not asked for are null. */
public record DemandResponse(
        int observations,
        BigDecimal elasticity,
        BigDecimal rSquared,
        DemandClass classification,
        List<ArcElasticity> arcElasticities,
        BigDecimal clearingPrice,
        BigDecimal predictedQuantity,
        List<YieldDemandPoint> yieldView,
        List<String> warnings) {

    public static DemandResponse of(ElasticityResult r, BigDecimal predictedQuantity,
            List<YieldDemandPoint> yieldView) {
        return new DemandResponse(r.observations(), r.elasticity(), r.rSquared(), r.classification(),
                r.arcElasticities(), r.clearingPrice(), predictedQuantity, yieldView, r.warnings());
    }
}
