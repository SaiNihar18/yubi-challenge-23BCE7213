package com.bondforge.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * The curve part of a pricing result. It records which curve was used, so the result can be
 * reproduced.
 *
 * @param curveName       name of the curve used
 * @param curveDate       date of the curve used
 * @param curveDirtyPrice dirty price per 100 off the curve with zero spread, 6 decimals
 * @param zSpreadBps      spread over the curve, in basis points, that gives the result's dirty price, 4 decimals
 */
public record CurveAnalysis(String curveName, LocalDate curveDate, BigDecimal curveDirtyPrice, BigDecimal zSpreadBps) {
}
