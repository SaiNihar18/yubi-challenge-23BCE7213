package com.bondforge.api;

import com.bondforge.api.dto.DemandRequest;
import com.bondforge.api.dto.DemandResponse;
import com.bondforge.batch.ItemPricer;
import com.bondforge.demand.DemandPoint;
import com.bondforge.demand.DemandYieldView;
import com.bondforge.demand.ElasticityCalculator;
import com.bondforge.demand.ElasticityResult;
import com.bondforge.demand.YieldDemandPoint;
import com.bondforge.pricing.PricingEngine;
import com.bondforge.service.SinglePricingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Investor demand elasticity. */
@RestController
@RequestMapping("/api/v1/demand")
@Tag(name = "Demand")
public class DemandController {

    private final SinglePricingService pricing;
    private final PricingEngine engine;

    public DemandController(SinglePricingService pricing, PricingEngine engine) {
        this.pricing = pricing;
        this.engine = engine;
    }

    @Operation(summary = "Fit demand against price; clearing price, prediction and optional yield view")
    @PostMapping("/elasticity")
    public DemandResponse elasticity(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(
                    examples = @ExampleObject(ApiExamples.DEMAND)))
            @Valid @RequestBody DemandRequest request) {
        List<DemandPoint> points = request.points();
        ElasticityResult result = ElasticityCalculator.calculate(points, request.issueSize());
        BigDecimal predicted = request.predictAtPrice() == null ? null
                : result.predictedQuantity(request.predictAtPrice());
        return DemandResponse.of(result, predicted, request.hasBond() ? yieldView(request, points) : null);
    }

    private List<YieldDemandPoint> yieldView(DemandRequest request, List<DemandPoint> points) {
        ItemPricer.Prepared prepared = pricing.prepare(request.toRef());
        return DemandYieldView.of(engine, prepared.schedule(), prepared.settlement(), points);
    }
}
