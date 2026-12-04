package com.bondforge.service;

import com.bondforge.domain.BondTerms;
import java.time.LocalDate;

/**
 * Which bond to price and when: a stored bond id or inline terms, and a trade date or an explicit
 * settlement date.
 *
 * @param bondId         stored bond id, or null when {@code bond} is given
 * @param bond           inline terms, or null
 * @param tradeDate      trade date, or null when {@code settlementDate} is given
 * @param settlementDate explicit settlement date, or null
 * @param curveName      curve to use, or null
 */
public record BondRef(String bondId, BondTerms bond, LocalDate tradeDate, LocalDate settlementDate,
        String curveName) {
}
