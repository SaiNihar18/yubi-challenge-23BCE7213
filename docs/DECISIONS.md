# Decisions

Each entry: what was chosen and why.

## D1. Java 21 and Spring Boot 3.5.16
Java 21 is the long-term support release the plan asks for. 3.5.16 is the newest 3.5 patch on Maven
Central at project start. The Enforcer plugin rejects other Java major versions, so every machine
and CI build the same way.

## D2. Pinned versions
The Boot parent pins libraries and most plugins. The Enforcer and JaCoCo plugins are pinned in
`pom.xml`. The wrapper pins Maven 3.9.16 and checks the SHA-256 of the download. The Enforcer rule
`[21,22)` is not a dependency range. It only states which toolchain is allowed.

## D3. Tests in `tests/`
The assignment requires a top-level `tests/` folder, so `pom.xml` overrides the Maven default.

## D4. LF line endings
`.gitattributes` forces LF (except `.cmd` files). Without it, a Windows checkout could give `mvnw`
CRLF endings, and the script would fail inside a Linux container.

## D5. Coverage check covers core packages only
The 80% line coverage rule applies to the pure core packages, where the financial math lives.

## D6. Bond amounts are stored without trailing zeros
`BondTerms` calls `stripTrailingZeros()` on face value and coupon rate. `BigDecimal.equals` treats
`100` and `100.00` as different. Without this, the same bond read back from the database
(`NUMERIC(20,6)`) would not equal the bond that was posted, which breaks the "same terms is a
no-op" rule and the per-batch schedule cache. Output code must use `toPlainString()`.

## D7. The February month-end rule of 30/360 is not implemented
Some 30/360 variants treat the last day of February as day 30. We follow the plan and do not.
Effect: a 30/360 half-year period from 31 Aug to 28 Feb counts 178 days, so that one coupon is
`face x rate x 178/360`, not exactly `face x rate / 2`. This applies to bonds whose coupon dates
fall on February month ends. The plan says regular 30/360 coupons are always exactly
`face x rate / f`. That is only true when no February month end is involved. A test pins this
behaviour.

## D8. `ReferencePeriod` has an `endOfMonth` field (plan lists three fields)
The plan defines `ReferencePeriod(refStart, refEnd, frequency)`. For a long first stub, ACT/ACT ICMA
must count notional periods further back than `refStart`. Doing that correctly for month-end bonds
needs the bond's end-of-month flag. Example: stub ending 28 Feb 2029 on a month-end bond. Two
periods back is 31 Aug 2028 with the flag, but 28 Aug 2028 without it.

## D9. ACT/ACT ICMA long stubs
The part of a long stub before `refStart` is split into notional periods. Their boundaries are
counted backward from `refEnd` in one step each (`Frequency.periodsBefore`), so they do not drift.
A reference period must be shorter than two coupon periods. This keeps the loop well defined.

## D10. Bad input versus programming errors
`BondForgeException` with an `ErrorCode` is for bad user input and failed calculations. A misuse
of an internal method (for example dates in the wrong order, or ACT/ACT ICMA without a reference
period) throws `IllegalArgumentException`. That is a bug in our code, not the user's input.

## D11. Business day search limit
Rolling to a business day stops after 366 days and throws `IllegalStateException`. A calendar with
no business day in a whole year can only come from a broken holiday file. Without the limit, the
loop would never end.

## D12. Settlement from a non-business trade date
T+n counts n business days after the trade date, so Saturday T+1 settles Monday. T+0 on a
non-business day rolls forward (FOLLOWING), as the plan says.

## D13. Length limits on optional text fields
`isin` is at most 12 characters and `calendarId` at most 32, to match the database columns in
Phase 7. Without this, a value could pass validation and then fail on insert.

## D14. The reference period of a regular coupon is the coupon period itself
The plan says `refStart = refEnd minus m months`. For a regular period that can drift. With
maturity 30 Aug (no EOM rule), the period ending 28 Feb 2029 really starts on 30 Aug 2028, but
28 Feb minus 6 months is 28 Aug 2028. ACT/ACT ICMA would then divide by 184 days instead of 182,
and the "regular coupon is exactly rate / f" rule would break. So a regular period uses its real
start and end. Only a stub uses a notional period, which is counted from maturity like every
other date (`Frequency.periodsBefore`).

## D15. The first coupon date must be on the maturity cycle
Coupon dates are counted back from maturity. If the first coupon date is not one of those dates,
the regular periods cannot end exactly on it. Such a bond is rejected with a message naming the
two nearest valid dates. Irregular last periods are not supported.

## D16. Bond term is at most 100 years
Century bonds exist. A longer term would only let a bad input create a huge schedule
(a 1,000-year monthly bond has 12,000 periods).

## D17. `ReferencePeriod` lives in `domain`
Each `CashFlow` (in `domain`) carries its reference period. `daycount` already depends on
`domain`, so keeping `ReferencePeriod` in `daycount` would make the two packages depend on each
other.

## D18. Cash flow amounts are per 100 face
Pricing works per 100 face, so the schedule stores amounts that way.
`Schedule.forFace(amount)` gives the amount for the real face value
(`amount x face / 100`, exact in `BigDecimal`).

## D19. The schedule generator takes a calendar object
`ScheduleGenerator.generate(terms, calendar)` gets the calendar from its caller. The caller looks
up `terms.calendarId()`. This keeps the generator free of any registry or file loading.

## D20. `TimedCashFlows` lives in `schedule`
Both the yield solver (`pricing`) and `RiskCalculator` (`risk`) need the cash flows with their
times. If it lived in `pricing`, `risk` and `pricing` would depend on each other. It is the
schedule seen from one settlement date, so it belongs in `schedule`. Dependencies now go one way:
`pricing` to `risk` to `schedule`.

## D21. `w` uses the reference period start
The plan says `quasiPrev = next minus m months`. That drifts the same way as D14 (30 Aug maturity:
28 Feb minus 6 months is 28 Aug, not 30 Aug). The engine uses the start of the current period's
reference period: the previous coupon date for a regular period, the notional start for a stub.

## D22. Compound discounting in the final period too
Some markets, and the Excel and Sheets `PRICE` function, use simple interest when one period or
less remains. The engine keeps one formula for every period, as the plan says. Prices in the last
coupon period can differ from Sheets slightly. A live-change drill.

## D23. The yield price uses unadjusted dates
Payment date adjustments change when money arrives, not the quoted yield, which is defined on the
coupon cycle. Curve pricing (Phase 4) uses real payment dates instead.

## D24. The solver also needs a small yield error, not only a small price error
The plan stops the solver when `|price error| < 1e-12 x target`. For a bond two days from maturity
the price moves only about 0.5 per unit of yield, so that rule accepts a yield up to 2e-10 away from
the true one, and the round-trip invariant (1e-10) failed on a random bond. The solver now also
requires `|price error / slope| < 1e-12` (the Newton estimate of the distance to the root). It
still always stops, because the bracket shrinks every step.

## D25. Yield search range and overflow
The solver searches `[-0.5, 2.0]` (config). A price-from-yield request accepts any finite yield
above `-f`. If the price overflows (for example a 100-year bond at -99.9999%), the request fails
with `YIELD_OUT_OF_RANGE` instead of returning infinity.

## D26. Rounding of a price-from-yield and a yield-from-price result
From a yield: round dirty and AI, then `clean = dirty - AI`. From a price: `clean` is the rounded
input price, then `dirty = clean + AI`. Both keep `dirty = clean + AI` exact.

## D27. Amounts for the real face value come from full-precision prices
`accruedAmount` and `settlementAmount` scale the unrounded per-100 values by `face / 100`, then
round. Scaling a rounded per-100 value would multiply its rounding error by the face.

## D28. The engine version is passed in
The core engine cannot read Maven build information without Spring. `PricingConfig` carries the
version string; the Spring layer will fill it from the build.
