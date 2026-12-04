package com.bondforge.evaluation;

/**
 * One result that broke a rule it must always follow. Any violation makes the run fail.
 *
 * @param quoteId the quote whose result is wrong
 * @param check   the rule that failed
 * @param detail  the numbers involved
 */
public record InvariantViolation(String quoteId, String check, String detail) {
}
