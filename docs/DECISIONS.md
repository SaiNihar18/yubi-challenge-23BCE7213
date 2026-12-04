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
`isin` is at most 12 characters and `calendarId` at most 32, to match the database column sizes.
Without this, a value could pass validation and then fail on insert.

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
coupon period can differ from Sheets slightly.

## D23. The yield price uses unadjusted dates
Payment date adjustments change when money arrives, not the quoted yield, which is defined on the
coupon cycle. Curve pricing uses real payment dates instead.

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

## D29. Curve pricing uses the same cash flows as the yield price
The cash flows are those with `accrualEnd > settlement`, the same set the accrued interest assumes.
If a payment date falls on or before settlement (possible with PRECEDING), its time is 0 and it is
not discounted, instead of using a negative time.

## D30. Which curve a quote uses
The latest curve with that name dated on or before settlement. A curve dated after settlement is
never used (future data). Unknown name: NOT_FOUND. Only future-dated curves: STALE_CURVE. The chosen
curve must also be at most `maxCurveAgeDays` (default 5) old.

## D31. Z-spread out of range uses YIELD_OUT_OF_RANGE
The error code list has no separate code for spreads. A spread is an extra yield over the curve, so
the yield code with a clear message ("needs a z-spread outside [-500, 10000] bps") fits best.

## D32. What the curve part of a result means
`curveDirtyPrice` is the price off the curve with zero spread. `zSpreadBps` is the spread that
reproduces the result's dirty price: solved for a yield or price quote, or the given spread for a
curve price. So every result with a curve answers "rich or cheap against the curve, and by how much".

## D33. Curve rows can come in any order
The loader sorts each curve's points by tenor before validating. A duplicate tenor is still caught,
because the validator requires strictly increasing tenors.

## D34. An unknown calendar id is an error
A bond whose `calendar_id` is not loaded fails with NOT_FOUND. Falling back to weekends only would
silently move payment and settlement dates.

## D35. Load errors never stop the run
A bad row is skipped and reported as `file:line: reason`. A file-level problem (missing file or
column) is one error at line 1 and that file loads nothing. Errors are sorted by line number.

## D36. Bond file defaults and spelling
`settlement_lag_days` defaults to 1 (T+1) and `end_of_month` to false when empty or absent. Enum
values ignore case (`semi_annual` works). Booleans must be `true` or `false`; anything else is an
error, never a silent false.

## D37. Sample ISINs are fictional
Sample bonds use `XS0000000001` style ids, which are not real ISINs. All sample data is fictional.

## D38. `demand.csv` has an optional `issue_size` column
The plan's columns are `bond_id, price, quantity`, but a clearing price needs an issue size and the
output file has a `clearing_price` column. An optional `issue_size` column carries it. It may be on
any row of a bond; two different values are a load error. Without it, no clearing price is given.

## D39. Arc elasticity averages bids at the same price
The midpoint formula needs two different prices. Bids at one price are averaged first. "Same price"
means the same `double`, so prices differing only beyond double precision cannot cause a division
by zero.

## D40. Extrapolated clearing price warns, it does not fail
A clearing price outside the observed prices is still reported, with a warning that it is an
extrapolation. Rising demand (b > 0) also only warns.

## D41. Classification uses the rounded elasticity
Elastic, inelastic and unit elastic are judged on b rounded to 6 decimals, the number the user
sees. Otherwise `-1.0000000000000002` would be called elastic while showing `-1.000000`.

## D42. Observations are sorted before use
The fit sorts points by price, then quantity, so the order of rows in the file never changes any
digit of the result.

## D43. Two error codes added: BATCH_TIMED_OUT and INTERNAL_ERROR
Plan G asks for a batch time limit and per-item error isolation, but the error list (plan E3) has
no code for "not priced in time" or for an unexpected failure. `BATCH_TIMED_OUT` marks items left
unpriced at the time limit. `INTERNAL_ERROR` marks an item that hit an unexpected exception (a bug),
so one bug cannot sink a whole batch. The REST API will map it to HTTP 500.

## D44. A batch item names its bond by id or carries it inline
`PricingRequest` has `bondId` (looked up in the `MarketContext`) or `bond` (inline terms). Inline
wins if both are given. Settlement is trade date plus the bond's lag on its calendar, unless an
explicit settlement date is given. The same shape serves the evaluation run and the REST API.

## D45. Results are written into an `AtomicReferenceArray` with compareAndSet
Workers write item i into slot i. At the time limit, the collector marks each still-empty slot as
timed out with compareAndSet. If a cancelled worker finishes late, its compareAndSet fails, so a
reported result can never change after the batch has returned. Normal runs see every write because
`Future.get()` and the atomic array both guarantee visibility.

## D46. A batch that times out returns partial results
Items finished in time keep their results; the rest get BATCH_TIMED_OUT. Workers check the deadline
between items, and waiting tasks are cancelled. Failing the whole batch would throw away good work.

## D47. Queue of 64 tasks with caller-runs back-pressure
With the default chunk size of 256, a 50,000-item batch is 196 tasks. A queue of 64 holds four tasks
per core on 16 cores. When it is full, the submitting thread prices a chunk itself, which slows
submission exactly when workers are busy. A pool that was already shut down is refused, because
caller-runs would silently drop tasks on a shut-down pool and the batch would only end at the time
limit.

## D48. Schedule cache keyed by `BondTerms`
`BondTerms` is a record with value equality, and amounts are normalized (D6), so two equal bonds
share a key. A bond's calendar comes from its `calendarId` within one batch, so the key fully
decides the schedule. The cache lives for one batch only.

## D49. No time left under 30/360 means no yield
Under 30/360, from the 30th to the 31st is 0 days. If settlement is on the 30th and the last payment
on the 31st, the price equals the last cash flow at every yield. Pricing from a yield still works
(duration 0). Solving a yield from a price now fails with YIELD_OUT_OF_RANGE and a clear message.
Before this, the solver returned -50% (the bracket end) as if it were an answer.

## D50. Engine version from Maven build information
The Spring Boot plugin's `build-info` goal writes the project version, and `PricingConfiguration`
passes it to the engine. Without that file (for example in an IDE) the version is `dev`. The build
time in that file comes from `project.build.outputTimestamp`, so builds stay reproducible.

## D51. NUMERIC columns without a precision limit
The plan gives fixed precisions, for example `coupon_rate NUMERIC(12,10)` and `yield NUMERIC(14,8)`.
PostgreSQL would silently round a bond posted with more decimals, so it would no longer equal the
posted bond (and pricing would differ). A very large but valid result would overflow a fixed column
and fail the whole batch transaction. Unlimited NUMERIC stores values exactly. CHECK constraints
stay.

## D52. Extra columns in `pricing_result` and `pricing_run`
A replayed run must return what the first call returned, so every reported number is stored:
`request_id`, `macaulay_duration`, `yield_elasticity`, `curve_dirty_price`, `z_spread_bps`,
`error_message`. `pricing_result.bond_id` is TEXT, because a failed item may carry an unknown,
overlong id that must not break the insert. `pricing_run` has `request_hash`.

## D53. Same idempotency key with different requests is CONFLICT
The plan says an existing key returns the stored run without recomputing. That would silently give
old numbers for a new request. The run stores a SHA-256 of the requests; a different request under
the same key is refused. Identical retries still return the stored run.

## D54. Idempotency race
Both racing requests may compute. The `UNIQUE` constraint lets one insert win; the loser's
transaction rolls back with `DuplicateKeyException`, and the service (outside the transaction,
because PostgreSQL aborts a transaction after an error) reads and returns the winner's run.

## D55. Curves are immutable like bonds
The same name and date with the same points is a no-op; different points are CONFLICT. Past
results name the curve they used, so it must not change.

## D56. Holidays are not stored in the database
The plan has no holiday table. Calendars are loaded at startup from `<data-dir>/holidays.csv`.
A bond whose calendar is missing fails with NOT_FOUND. A limitation: changing the holiday file can
change how an old bond settles when priced again.

## D57. Only the bonds and curves a batch mentions are loaded
One query for bond ids and one for curve names, instead of one query per item.

## D58. Inline bonds in a batch are not stored
A batch may carry bond terms inline. They are priced and the results are stored, but the terms are
not added to the `bond` table. The request hash covers them.

## D59. Error codes INVALID_REQUEST and DATABASE_UNAVAILABLE, and their statuses
The plan's list has no code for a malformed request or a database outage. `INVALID_REQUEST` (400)
covers bad JSON, unknown fields and field validation. `DATABASE_UNAVAILABLE` is 503. Besides the
plan's mappings: INVALID_BOND_TERMS, INVALID_SETTLEMENT, INVALID_PRICE, INVALID_DEMAND_DATA are 400.

## D60. Unknown JSON fields are rejected
`fail-on-unknown-properties` is on. A typo such as `cuponRate` is an error, never silently ignored.

## D61. Exactly one of bondId or bond, and of tradeDate or settlementDate
A pricing request naming both would be ambiguous. The plan allows an explicit settlement date
"instead" of the trade date, so exactly one of the two is required.

## D62. An invalid item structure fails the whole batch; bad data fails only its item
A missing field, both yield and price, or invalid inline bond terms give 400 for the whole request,
naming the item. A stored bond that does not exist, an impossible price or a stale curve is an error
on that item only; the rest of the batch is priced and stored.

## D63. Numbers from outside are limited to 30 digits on each side of the point
`@Digits` on the API and `NumberLimits` in the CSV reader. Without it, `1e999999999` is accepted
and later needs about a gigabyte of memory.

## D64. springdoc 2.8.17
The 2.8 line is built for Spring Boot 3.5. The 3.x line targets Boot 4.

## D65. One item pricer for batch and single requests
`ItemPricer` resolves bond, calendar, settlement, schedule and curve for both paths, so the single
endpoint and the batch endpoint cannot give different numbers for the same input.

## D66. The evaluation run checks and stores, in that order
Evaluation is computed from the files and written even if the database holds older data. Stored
bonds and curves are immutable, so a different version under the same id is reported as a database
warning in `summary.md`. `app.persist-results=false` skips the database (used by tests).

## D67. Exit codes
0: every self check passed (bad input rows are reported, not fatal). 1: an invariant failed.
2: nothing to evaluate (no bonds or no quotes loaded), so a wrong data folder is not "success".

## D68. Which files are required
`bonds.csv` and `quotes.csv` are required. `curves.csv`, `holidays.csv` and `demand.csv` are
optional; a missing optional file is not an error.

## D69. Self check details
"No negative price" is checked on the dirty price. A clean price can be legitimately negative at an
extreme yield mid-period (dirty below accrued). Accrued at most one coupon applies to regular
periods only, as the plan says. Checks that need the price to depend on the yield are skipped when
it cannot (D49).

## D70. Container user
The image has no `USER` line. The entrypoint starts as root only to read who owns `/output`, then
runs Java with `setpriv` as that user (or as an unprivileged `app` user if root owns it). A fixed
non-root user would fail to write results into a folder mounted from a Linux host.

## D71. Port 8080 is published only in serve mode
The evaluation run needs no port. Publishing it there would make the one command fail on a machine
where 8080 is busy, so it is in `docker-compose.serve.yml`.

## D72. Large inputs are split into several batches
Above the batch size limit (50,000) the evaluation prices in several batches, each stored as one run.

## D73. Benchmark queue holds every chunk
The pool's caller-runs rule makes the submitting thread price chunks when the queue is full. In a
benchmark by thread count that adds an uncounted thread, so the benchmark and the determinism test
size the queue to hold every chunk. The application keeps the bounded queue of 64.

## D74. Benchmarks run without the coverage agent
`make bench` passes `-Djacoco.skip=true`. The agent adds work to the code being measured.

## D75. Benchmark batch above the default limit
The plan asks for 100,000 items, above the default batch limit of 50,000. The benchmark sets its
own limit. The application default is unchanged.

## D76. The image runs on its own, without a database
A reviewer may run `docker build` and `docker run` instead of Compose. The image therefore defaults
to evaluating the bundled sample data with database storage off, so it never fails for lack of a
database. Compose, the documented one command, switches storage on, and CI checks the stored rows.

## D77. One Maven step in the image build, retried
The plan asked for a separate `dependency:go-offline` layer. It downloads much more than the jar
needs, and with a BuildKit cache mount the layer holds nothing useful. The image now runs one
`mvn package`, up to 3 times with a wait, because Maven Central can answer 429 Too Many Requests.
