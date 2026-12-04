package com.bondforge.evaluation;

import com.bondforge.demand.ElasticityResult;

/**
 * The elasticity analysis of one bond, or why it could not be done.
 *
 * @param bondId the bond
 * @param result the analysis, or null
 * @param error  error code and message, or null
 */
public record DemandOutcome(String bondId, ElasticityResult result, String error) {
}
