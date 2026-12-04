# Google Sheets parity cases

`sheets_reference.csv` holds 8 bonds. The `expected_*` columns are empty until they are filled
from Google Sheets. `SheetsParityTest` is skipped while every expected column is empty.

## How to fill a row

Put the row's inputs in cells, then use these formulas (redemption is always 100):

| Column | Formula |
|---|---|
| `expected_price` | `=PRICE(settlement, maturity, rate, yield, 100, frequency, basis)` |
| `expected_yield` | `=YIELD(settlement, maturity, rate, price_for_yield, 100, frequency, basis)` |
| `expected_duration` | `=DURATION(settlement, maturity, rate, yield, frequency, basis)` |
| `expected_mduration` | `=MDURATION(settlement, maturity, rate, yield, frequency, basis)` |
| `expected_couppcd` | `=TEXT(COUPPCD(settlement, maturity, frequency, basis), "yyyy-mm-dd")` |
| `expected_coupncd` | `=TEXT(COUPNCD(settlement, maturity, frequency, basis), "yyyy-mm-dd")` |

Copy numbers with at least 8 decimals. Use Format, Number, Custom `0.0000000000`, so the cell
shows enough digits. A cell can be left empty: the test only checks filled cells.

## Why these cases

- Basis 0 (US 30/360) maps to `THIRTY_360_BOND_BASIS`. Basis 1 (actual/actual) maps to
  `ACT_ACT_ICMA`, which is how Sheets measures a coupon period for these functions.
- No date is on the 31st and none is a February month end, where the Sheets 30/360 rules for
  February differ from ours (DECISIONS D7).
- Every case has more than one coupon left. With one period left, Sheets switches to simple
  interest, and the engine does not (DECISIONS D22).
- The test gives each bond an issue date on a coupon date before settlement, so the current
  period is regular, as Sheets assumes.
