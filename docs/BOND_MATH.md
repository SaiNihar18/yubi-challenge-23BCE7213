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
