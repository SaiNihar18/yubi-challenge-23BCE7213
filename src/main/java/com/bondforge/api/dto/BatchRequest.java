package com.bondforge.api.dto;

import com.bondforge.batch.PricingRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.ArrayList;
import java.util.List;

/** A batch of pricing items. Results come back in the same order. */
public record BatchRequest(@NotNull List<@NotNull @Valid BatchItemRequest> items) {

    public List<PricingRequest> toPricingRequests() {
        List<PricingRequest> requests = new ArrayList<>(items.size());
        for (int i = 0; i < items.size(); i++) {
            requests.add(items.get(i).toPricingRequest(i));
        }
        return requests;
    }
}
