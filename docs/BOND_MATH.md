# Bond Math

Every formula the engine uses, in plain English, with a worked example.
Sections are added with the code that implements them.

## 1. Units

- Rates are decimals. `0.0725` means 7.25%. A coupon of `7.25` is rejected with a hint.
- Prices are per 100 of face value.
- Dates are `LocalDate`. No time zones.
- Year fractions are `BigDecimal` with 34 significant digits (`MathContext.DECIMAL128`). They are
  ratios of whole numbers, so they are exact or very close to exact.

## 2. Bond terms

A bond is a `BondTerms` record. It is checked when created, so an invalid bond cannot exist.

| Rule | Example of a rejected value |
|---|---|
| `bondId` present, not blank, at most 32 characters | `""` |
| `isin` optional, at most 12 characters | 13 characters |
| `faceValue > 0` | `0` |
| `0 <= couponRate <= 1` | `7.25`, `-0.01` |
| `maturityDate > issueDate` | same day |
| `issueDate < firstCouponDate <= maturityDate` (if given) | first coupon on issue date |
| `0 <= settlementLagDays <= 5` | `6` |

A zero coupon bond is a bond with `couponRate = 0`. It uses the same code path.

## 3. Day count conventions

A day count turns two dates into a number of days and a fraction of a year.
Accrued interest is `face x couponRate x yearFraction`.

| Convention | Days | Year fraction |
|---|---|---|
| ACT/360 | actual days | `days / 360` |
| ACT/365 Fixed | actual days | `days / 365` |
| ACT/ACT ISDA | actual days | `days in non-leap years / 365 + days in leap years / 366` |
| ACT/ACT ICMA | actual days | `days / (f x days in the reference period)` |
| 30/360 Bond Basis | `360(Y2-Y1) + 30(M2-M1) + (D2-D1)` after the day rules | `days / 360` |
| 30E/360 | same formula, different day rules | `days / 360` |

### 30/360 day rules

- **Bond Basis:** if D1 is 31, set D1 = 30. Then, if D2 is 31 and D1 is 30, set D2 = 30.
  The end day is only changed when the start day was 30 or 31.
- **30E/360:** if D1 is 31, set D1 = 30. If D2 is 31, set D2 = 30. Always.

Worked example (plan example 5):

| Dates | Bond Basis | 30E/360 | Why |
|---|---|---|---|
| 31 Jan to 31 Mar 2026 | 60 | 60 | D1 = 31 becomes 30, so D2 = 31 also becomes 30 in both |
| 15 Jan to 31 Mar 2026 | 76 | 75 | D1 = 15, so Bond Basis keeps D2 = 31; 30E/360 always cuts it to 30 |

The special February month-end rule of some 30/360 variants is not used. So 28 Feb counts as
day 28, and a regular half-year period ending on 28 Feb can be 178 days, not 180. See DECISIONS D7.

### Accrued interest example (plan example 3)

Face 100, 6% semi-annual, previous coupon 15 Jan 2026, settlement 10 Mar 2026.

- 30/360: `30 x 2 + (10 - 15) = 55` days. `AI = 100 x 0.06 x 55 / 360 = 0.916667`.
- ACT/365F: 16 days left in January + 28 in February + 10 in March = 54 days.
  `AI = 6 x 54 / 365 = 0.887671`.

### ACT/ACT ISDA example (plan example 6)

1 Nov 2027 to 1 Mar 2028. 61 days fall in 2027 (not a leap year) and 60 days in 2028 (a leap year).
`61 / 365 + 60 / 366 = 0.331058`.

### ACT/ACT ICMA

The year fraction is measured against the coupon period the dates belong to, the **reference
period**. Inside one period: `days(start, end) / (f x days(refStart, refEnd))`.

- A full regular period is always exactly `1 / f`. A 181-day and a 184-day half year both give 0.5.
  So every regular coupon is exactly `face x rate / f`.
- **Short first stub:** measured against the full notional period that ends on the first coupon
  date. Example: 1 Mar to 15 Jul 2026, notional period 15 Jan to 15 Jul (181 days):
  `136 / (2 x 181)`.
- **Long first stub:** the part before `refStart` is split into earlier notional periods, counted
  backward from the stub end, and each part uses its own period length. Example: 1 Nov 2025 to
  15 Jul 2026 = `0.5` (15 Jan to 15 Jul) + `75 / (2 x 184)` (1 Nov 2025 to 15 Jan 2026, inside the
  184-day notional period 15 Jul 2025 to 15 Jan 2026).

## 4. Coupon dates one period back

`Frequency.periodsBefore(anchor, k, endOfMonth)` gives the date k coupon periods before an anchor.
It always subtracts `k x 12 / f` months **from the anchor in one step**. Stepping from the previous
result would drift: 31 Aug minus 6 months is 28 Feb, and 28 Feb minus 6 months is 28 Aug.

End-of-month rule: if `endOfMonth` is true and the anchor is the last day of its month, the result
moves to the last day of its month. Example (plan example 7) with anchor 31 Aug 2030:
28 Feb 2030, 31 Aug 2029, 28 Feb 2029, 31 Aug 2028, 29 Feb 2028.

## 5. Business days and settlement

A calendar says whether a date is a business day. `WeekendCalendar` skips Saturday and Sunday.
`HolidayListCalendar` also skips a list of dates. The sample holidays are fictional test data, not
an official exchange calendar.

| Convention | Rule |
|---|---|
| UNADJUSTED | keep the date |
| FOLLOWING | move forward to the next business day |
| PRECEDING | move back to the previous business day |
| MODIFIED_FOLLOWING | move forward, unless that changes the month; then move back |

Example (plan example 8): 31 Jan 2026 is a Saturday. FOLLOWING gives Monday 2 Feb.
MODIFIED_FOLLOWING would leave January, so it moves back to Friday 30 Jan.

**Settlement** (see section 6 for how settlement picks a period) is the trade date plus `settlementLagDays` business days (T+1 by default, as in India).
Each step goes to the next business day after the previous one. Example (plan example 9): a trade
on Friday 4 Dec 2026 settles on Monday 7 Dec 2026. With a lag of 0, a trade on a non-business day
settles on the next business day.

## 6. Cash flow schedule

A schedule is the list of coupon periods from issue to maturity. Let `m = 12 / f` months.

**Step 1. Coupon dates, counted back from maturity.** The k-th date is `maturity minus k x m months`,
always computed from maturity in one step (section 4). We keep dates while they are after the issue
date and, if a first coupon date is given, not before it.

**Step 2. The first period.** It runs from the issue date to the first coupon date. One regular
period before the first coupon date is the *notional start*.
- Notional start equals the issue date: a regular period.
- Notional start before the issue date: a **short stub** (less than one period).
- With a first coupon date further away: a **long stub** (more than one period).

A first coupon date must be one of the dates from step 1, otherwise the bond is rejected. This is
what lets every regular period end exactly on a cycle date.

**Step 3. Each period stores:**

| Field | Meaning |
|---|---|
| `accrualStart`, `accrualEnd` | interest accrues between these, **unadjusted** |
| `reference` | regular period for ACT/ACT ICMA: the period itself, or the notional period for a stub |
| `paymentDate` | `accrualEnd` moved by the business day convention |
| `coupon` | `100 x couponRate x yearFraction(accrualStart, accrualEnd)`, per 100 face |
| `principal` | 100 on the last period, 0 otherwise (bullet bond) |
| `stub` | true for an irregular first period |

**Why accrual dates stay unadjusted.** If a coupon date falls on Saturday, the money arrives on
Monday, but the coupon amount does not grow by two days. This is the normal bond convention.

**Coupon size by convention.** Under 30/360 and ACT/ACT ICMA a regular coupon is `100 x rate / f`
(30/360 has an exception at February month ends, see DECISIONS D7). Under ACT/365F, ACT/360 and
ACT/ACT ISDA it depends on the number of days: a 6% semi-annual ACT/365F bond pays
`6 x 181 / 365 = 2.975342` for 15 Jan to 15 Jul 2026, and `6 x 184 / 365 = 3.024658` for the next half.

**Worked example (plan example 7).** Maturity 31 Aug 2030, semi-annual, EOM rule, issue 31 Aug 2027:
coupons on 29 Feb 2028, 31 Aug 2028, 28 Feb 2029, 31 Aug 2029, 28 Feb 2030, 31 Aug 2030.
With maturity 30 Aug 2030 and no EOM rule, the dates are 29 Feb 2028, 30 Aug 2028, 28 Feb 2029,
30 Aug 2029, 28 Feb 2030, 30 Aug 2030. They come back to the 30th after every February.

**Short stub example.** 6% semi-annual 30/360, issue 1 Mar 2026, maturity 15 Jan 2031. First coupon
15 Jul 2026 for `30 x 4 + 14 = 134` days: `6 x 134 / 360 = 2.233333`. Then 9 regular coupons of 3.

**Settlement and the current period.** The current period is the one with
`accrualStart <= settlement < accrualEnd`. Settlement on a coupon date belongs to the next period,
because that coupon is paid to the seller. Settlement before issue, or on or after maturity, is
rejected with `INVALID_SETTLEMENT`.

## 7. Accrued interest

The seller earned part of the next coupon, so the buyer pays it to them on top of the clean price.

`AI = 100 x couponRate x yearFraction(previous coupon date, settlement)` per 100 face, using the
bond's day count and the current period's reference period.

- Settlement on a coupon date: `AI = 0`. That coupon goes to the seller.
- For the real face value the amount is scaled from the full-precision AI, not the rounded one.
  Example: 1,000,000 face, 6%, 55 days of 30/360: `1,000,000 x 0.06 x 55 / 360 = 9,166.666667`.
  Scaling the rounded 0.916667 would give 9,166.67, off by 0.003.

## 8. Price from yield (street convention)

**Clean price** is what is quoted. **Dirty price** is what the buyer pays: `Dirty = Clean + AI`.

For the cash flows paid after settlement, k = 0, 1, ..., n-1 in schedule order:

```
next = end of the current period (unadjusted)
prev = start of the current period's reference period
w    = yearFraction(settlement, next) / yearFraction(prev, next)    (bond's own day count)
t_k  = w + k                                                         (time in coupon periods)
Dirty = sum of CF_k / (1 + y/f)^(t_k)                                (CF per 100 face)
Clean = Dirty - AI
```

- `w` is the part of the current period still to run. On a coupon date `w = 1`.
  In a long first stub `w` can be more than 1.
- `y` is an annual yield compounded f times a year, as the market quotes it.
- Discounting uses **unadjusted** dates, so a payment moved from Saturday to Monday does not change
  the price from a yield. The yield is a quoting convention on the coupon cycle, not a money
  timing model. (Curve pricing in Phase 4 uses the real payment dates.)
- A yield at or below `-f` is rejected (`1 + y/f` would not be positive). A yield that makes the
  price overflow is rejected too, with `YIELD_OUT_OF_RANGE`.

**Worked example 1.** 8% annual 30/360, 15 Jan 2026 to 15 Jan 2029, settled on the issue date,
yield 10%: `8/1.1 + 8/1.21 + 108/1.331 = 7.272727 + 6.611570 + 81.141998 = 95.026296`.

**Worked example 2.** 10% semi-annual, yield 10%, on a coupon date: each coupon of 5 is discounted
at 5% per period, so the price is exactly par, `100.000000`.

**Worked example 4.** Zero coupon, 4 semi-annual periods before maturity, yield 8%:
`100 / 1.04^4 = 85.480419`.

## 9. Yield from price (the solver)

We need `y` with `Dirty(y) = cleanPrice + AI`. There is no formula for it, so we search.

1. Price falls strictly as yield rises, so there is at most one answer.
2. The search range is `[-0.5, 2.0]` (config). If the target price is outside
   `[Dirty(2.0), Dirty(-0.5)]`, no yield in the range fits, and we reject it with
   `YIELD_OUT_OF_RANGE`, naming the price range that is possible.
3. Start at the coupon rate (0.05 for a zero coupon bond). The same input always takes the same path.
4. **Newton step:** `y_new = y - (Dirty(y) - target) / Dirty'(y)`, with the exact derivative
   `Dirty'(y) = - sum of t_k x CF_k / (f x (1 + y/f)^(t_k + 1))`.
5. If the Newton step leaves the bracket, or does not reduce the error, bisect instead. Every step
   also shrinks the bracket, so the search cannot run away.
6. Stop when the price error is below `1e-12 x target` **and** the estimated yield error
   `|error / Dirty'(y)|` is below `1e-12`, or the bracket is narrower than `1e-14`.
   After 200 steps: `SOLVER_DID_NOT_CONVERGE`.

Why the second stop condition: two days before maturity the price hardly moves with yield
(about 0.5 per unit of yield). A price error of 1e-10 would then still allow a yield error of
2e-10. See DECISIONS D24.

## 10. Risk measures

With `PV_k = CF_k / (1 + y/f)^(t_k)`:

| Measure | Formula | Meaning |
|---|---|---|
| Macaulay duration | `sum (t_k / f) x PV_k / Dirty` | average time to the money, weighted by value, in years |
| Modified duration | `Macaulay / (1 + y/f)` | % price change for a 1.00 change in yield |
| Convexity | `sum t_k (t_k + 1) x PV_k / (f^2 (1 + y/f)^2) / Dirty` | how much duration changes as yield moves |
| DV01 | `Modified x Dirty x 0.0001` | price change per 100 face for a 1 basis point move |
| Yield elasticity | `- Modified x y` | % price change for a 1% relative change in yield |

Worked example 1: Macaulay = `(1 x 7.272727 + 2 x 6.611570 + 3 x 81.141998) / 95.026296 = 2.777356`
years, Modified = `2.777356 / 1.1 = 2.524869`.

The tests check these formulas against finite differences: modified duration against
`(P(y-h) - P(y+h)) / (2h P)` and convexity against `(P(y+h) + P(y-h) - 2P) / (P h^2)`.

## 11. Numbers, determinism and rounding

- **BigDecimal** (34 digits) for year fractions, coupons and accrued interest. They are ratios of
  whole numbers, so they stay exact.
- **double** for discounting, the solver and risk, because BigDecimal has no fractional powers.
- **StrictMath** for `pow`, never `Math`. `StrictMath` gives the same bits on every JVM and CPU;
  `Math` may use faster CPU-specific code. A test fails the build if a core file calls `Math.`.
- Cash flows are summed in schedule order only, so the result does not depend on threads.
- **Rounding only at the output**, HALF_EVEN: prices and AI 6 decimals, yield 8, durations and
  convexity 6, DV01 8.
- **Consistency:** dirty and AI are rounded first, then `clean = dirty - AI`, so
  `dirty = clean + AI` holds exactly in every output. From a price: `clean` is the rounded input
  and `dirty = clean + AI`.

## 12. Where Google Sheets or Excel differ

- **Last period:** Sheets `PRICE` switches to simple interest when one period or less remains. The
  engine always uses the compound formula (DECISIONS D22). The parity cases avoid the last period.
- **30/360 (basis 0):** Sheets applies US February month-end rules. The engine does not (D7).
- **Actual/actual (basis 1):** Sheets measures against the coupon period length, like ACT/ACT ICMA.
- **Business days:** Sheets ignores them. The engine adjusts payment dates, but does not use them
  for the yield price, so the results still match.

## 13. Zero curve and curve pricing

A **zero curve** gives, for each tenor (years from the curve date), the rate for money paid at
that single time. Our rates are **continuously compounded** decimals.

**Interpolation.** Between two points the rate is a straight line. Before the first point and
after the last point it stays flat. Example with points (1y, 6%), (3y, 7%), (10y, 7.5%):
`z(2) = 6.5%`, `z(0.25) = 6%`, `z(30) = 7.5%`. Linear zero rates are the simplest scheme that
needs no extra assumptions. Flat ends avoid inventing a slope where there is no data.

**Discount factor** at t years with a spread s: `DF(t) = exp(-(z(t) + s) x t)`.

**Curve price:** `CurveDirty(s) = sum of CF_k x DF(t_k)` over the cash flows still owed to the
buyer, with `t_k = days(settlement, payment date) / 365` (ACT/365F). Unlike the yield price, this
uses the **adjusted** payment date, because the curve models when money really arrives. Example:
with a flat 7% curve, a zero coupon paying 100 in t years is worth `100 x exp(-0.07 x t)`.

**Z-spread:** the constant s added to the whole curve so that `CurveDirty(s)` equals the market
dirty price. It is the extra return the market wants for this bond over the curve (credit and
liquidity). It is solved with the same bracketed Newton solver as the yield, in
`[-0.05, 1.0]` (-500 to 10,000 bps), using the derivative `dCurveDirty/ds = - sum of t_k x PV_k`.
Reported in basis points with 4 decimals.

**Every result records the curve name and date**, so the same inputs always give the same output.

## 14. Market data checks

A curve is refused (`INVALID_CURVE`) unless it has at least 2 points, tenors greater than 0 and
strictly increasing, and every rate between -5% and 50%. A rate of `7` instead of `0.07` is caught.

A curve is **stale** (`STALE_CURVE`) if it is dated after settlement (future data) or more than
5 days (config) before settlement. When several curves share a name, the latest one dated on or
before settlement is used.

## 15. Input files

| File | Columns (any order; optional in brackets) |
|---|---|
| `bonds.csv` | `bond_id, face_value, coupon_rate, frequency, day_count, issue_date, maturity_date, business_day_convention, calendar_id, [isin], [first_coupon_date], [end_of_month = false], [settlement_lag_days = 1]` |
| `quotes.csv` | `quote_id, bond_id, trade_date, quote_type (CLEAN_PRICE or YIELD), value, [curve_name]` |
| `curves.csv` | `curve_name, curve_date, tenor_years, zero_rate` (one row per point) |
| `holidays.csv` | `calendar_id, date, [description]` |

The reader is strict: values are trimmed, quoted fields are refused, and a row with the wrong
number of cells is refused. A bad row is reported as `file:line: reason` and skipped; the other
rows still load. A missing file or missing column fails that file only. Enum values ignore case.

## 16. Price elasticity of demand

"Price elasticity of demand" is unusual for a pricing engine, so BondForge covers both readings:

1. **Price sensitivity to yield** (bond math): duration, convexity, DV01 and yield elasticity
   `E = -ModifiedDuration x yield` (section 10).
2. **Investor demand elasticity** (economics): how the quantity investors bid for changes when the
   price changes. This fits primary issuance and placement on a debt platform.

The rest of this section is the second reading.

**Elasticity** is the percentage change in quantity divided by the percentage change in price. A
value of -20 means a 1% higher price cuts demand by about 20%. Bond prices move in small
percentages, so large values are normal.

**Log-log regression.** With `x = ln P` and `y = ln Q`, fit a straight line by least squares:

```
b = sum (x - xbar)(y - ybar) / sum (x - xbar)^2     (the elasticity)
a = ybar - b x xbar
R^2 = 1 - sum (y - a - b x)^2 / sum (y - ybar)^2
```

The model is `Q = e^a x P^b`, so b is the same at every price. R^2 close to 1 means the line
explains the data well. If every quantity is equal, b = 0 and R^2 = 1.

**Arc (midpoint) elasticity** between two neighbouring prices needs no model:

```
((Q2 - Q1) / ((Q1 + Q2) / 2)) / ((P2 - P1) / ((P1 + P2) / 2))
```

Example: price 99 to 101, quantity 1100 to 900: `(-200 / 1000) / (2 / 100) = -10`.

**Predicted demand** at a price P: `Q = e^a x P^b = exp(a + b ln P)`.

**Clearing price** for an issue of size S: the price at which predicted demand equals S,
`P* = exp((ln S - a) / b)`. If b = 0 there is none. If P* is outside the observed prices, the
result warns that it is an extrapolation.

**Labels:** elastic if `|b| > 1`, inelastic if `|b| < 1`, unit elastic otherwise (judged on b
rounded to 6 decimals). If `b > 0` there is a warning: investors normally buy less as the price
rises, because a higher price means a lower yield.

**Rules.** At least 3 points, all prices and quantities above 0, at least 2 different prices.
Otherwise `INVALID_DEMAND_DATA`.

**Yield view.** Each observed price can be turned into the bond's yield at that price, to show
demand against yield.

**Worked example 10.** Points taken from `Q = 1000 x P^-2.5` give `b = -2.5` (within 1e-12) and
R^2 = 1. For that curve, size 31.25 clears at price 4, since `1000 / 4^2.5 = 31.25`.

**Sample data results** (from the engine on `data/sample/demand.csv`; the sample data is
fictional):

| Bond | Elasticity b | R^2 | Issue size | Clearing price |
|---|---|---|---|---|
| GSEC-710-2034 | -20.137115 | 0.996441 | 5000 | 100.006705 |
| CORP-ANN-365 | -20.112923 | 0.996567 | 600 | 102.099542 |
| ZERO-2031 | -9.078107 | 0.996506 | 1100 | 75.604769 |

**File.** `demand.csv`: `bond_id, price, quantity, [issue_size]`. The issue size is needed only for
the clearing price, and may be written once per bond.
