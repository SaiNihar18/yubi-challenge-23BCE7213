package com.bondforge.error;

/**
 * Every kind of error the engine reports on purpose.
 *
 * <p>Each code names one clear problem, so a caller can react to it without reading the message.
 * The REST API maps each code to an HTTP status.
 */
public enum ErrorCode {
    /** A bond term is missing or breaks a rule, for example a coupon of 7.25 instead of 0.0725. */
    INVALID_BOND_TERMS,
    /** The settlement date is before issue or on or after maturity. */
    INVALID_SETTLEMENT,
    /** A price is missing, not positive, or not a finite number. */
    INVALID_PRICE,
    /** No yield inside the allowed range gives the requested price. */
    YIELD_OUT_OF_RANGE,
    /** The root finder did not reach the required accuracy in the allowed iterations. */
    SOLVER_DID_NOT_CONVERGE,
    /** A yield curve has too few points, unsorted tenors or impossible rates. */
    INVALID_CURVE,
    /** A yield curve is dated after settlement or is too old. */
    STALE_CURVE,
    /** Demand observations cannot support an elasticity fit. */
    INVALID_DEMAND_DATA,
    /** A batch has more items than the configured limit. */
    BATCH_TOO_LARGE,
    /** A requested bond, curve or run does not exist. */
    NOT_FOUND,
    /** Data with the same key already exists with different content. */
    CONFLICT,
    /** An input file is missing a column or has a malformed row. */
    INVALID_INPUT_FILE,
    /** A batch item was not priced because the batch reached its time limit. */
    BATCH_TIMED_OUT,
    /** An unexpected failure inside the engine, kept to one batch item. Always a bug to report. */
    INTERNAL_ERROR,
    /** An API request is malformed: missing or wrong fields, bad JSON, unknown names. */
    INVALID_REQUEST,
    /** The database could not be reached or rejected an operation. */
    DATABASE_UNAVAILABLE
}
