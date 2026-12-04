# Edge case data

Deliberately broken and tricky inputs. `make run-edge` runs on this folder to show how bad input
is reported. The normal sample run (`data/sample`) has no errors.

Every problem below must give a clear error naming the file and line, or the quote and an error
code. None may crash the run or produce a silent wrong number.

## bonds.csv

| Line | Bond | Problem | Expected |
|---|---|---|---|
| 2 | EDGE-OK | valid | loads |
| 3 | EDGE-PERCENT | coupon `7.25` instead of `0.0725` | rejected, hint to use a decimal |
| 4 | EDGE-BAD-FACE | face value `abc` | rejected, not a number |
| 5 | EDGE-BACKWARDS | maturity before issue | rejected |
| 6 | EDGE-BAD-DAYCOUNT | day count `ACT/999` | rejected, lists allowed values |
| 7 | EDGE-QUOTED | quoted field | rejected, quoting not supported |
| 8 | EDGE-OK | same id again | rejected, duplicate bond_id |
| 9 | EDGE-SHORT-ROW | too few columns | rejected, column count |
| 10 | EDGE-OFF-CYCLE | first coupon not on the maturity cycle | rejected, names nearest dates |
| 11 | EDGE-NO-CALENDAR | calendar `IN-EDGE` never loads | loads; its quote fails with NOT_FOUND |

## quotes.csv

| Quote | Problem | Expected |
|---|---|---|
| E01-OK | valid, with a good curve | priced |
| E02-AFTER-MATURITY | trade after maturity | INVALID_SETTLEMENT |
| E03-IMPOSSIBLE-PRICE | clean price 100000 | YIELD_OUT_OF_RANGE |
| E04-NEGATIVE-PRICE | clean price -5 | INVALID_PRICE |
| E05-UNKNOWN-BOND | bond not in bonds.csv | NOT_FOUND |
| E06-BAD-TYPE | quote type `MID` | load error |
| E07-NOT-A-NUMBER | value `seven` | load error |
| E08-STALE-CURVE | curve 67 days older than settlement | STALE_CURVE |
| E09-BROKEN-CURVE | curve that failed to load | NOT_FOUND |
| E10-NO-CALENDAR | bond calendar missing | NOT_FOUND |
| E11-FUTURE-CURVE | only curve is dated after settlement | STALE_CURVE |
| E12-BAD-DATE | 30 February | load error |

## curves.csv

| Curve | Problem | Expected |
|---|---|---|
| EDGE-GOOD | valid | loads |
| EDGE-STALE | dated 2026-10-01 | loads; quotes using it fail as stale |
| EDGE-DUPLICATE-TENOR | tenor 2 twice | rejected |
| EDGE-PERCENT-RATE | rates 6.5 and 7.2 instead of decimals | rejected |
| EDGE-ONE-POINT | a single point | rejected |

## demand.csv

| Rows | Series or line | Problem | Expected |
|---|---|---|---|
| 2 to 4 | EDGE-RISING | demand rises with price | analysed, with a warning |
| 5 to 6 | EDGE-TWO-POINTS | only 2 points | INVALID_DEMAND_DATA |
| 7 to 9 | EDGE-ONE-PRICE | all prices equal | INVALID_DEMAND_DATA |
| 10 | EDGE-BAD | quantity -5 | load error |
| 11 | EDGE-BAD | price `abc` | load error |
| 13 | EDGE-BAD | issue size differs from line 12 | load error |

## holidays.csv

The `date` column is missing, so the whole file is rejected with one error at line 1.
