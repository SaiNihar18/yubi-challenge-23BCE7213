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
`BondEngineException` with an `ErrorCode` is for bad user input and failed calculations. A misuse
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
