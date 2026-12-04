# AI Assistance Audit Log

## Tools used

- **Claude Code** (Anthropic's coding agent, run from VS Code) with the models **Claude Opus 5.5**
  (phases with the hardest logic: day counts, schedules, pricing, curves, concurrency, docs) and
  **Claude Sonnet 5.5** (setup, demand, storage, API, Docker, benchmarks).
- The work followed a written build plan, one phase at a time, with a review and a commit after
  each phase. GitHub Actions ran the database and Docker checks that could not run on the laptop.

Only real problems found in AI-written code are recorded here. None is invented.

## Summary

| # | Phase | Problem | Found by |
|---|---|---|---|
| 1 | 0 | One Maven plugin left unpinned | Enforcer rule on first build |
| 2 | 1 | Wrong claim that 30/360 half years are always exactly 0.5 | Hand check of a test value |
| 3 | 3 | `Math.min` in core code, against the StrictMath rule | New architecture test |
| 4 | 3 | Face amounts scaled from rounded prices (off by 0.003 on 1,000,000) | Hand-computed test value |
| 5 | 3 | Overflow surfaced as a raw exception instead of an error code | Edge case test |
| 6 | 3 | Solver stop rule allowed 2e-10 yield error near maturity | Random round-trip invariant |
| 7 | 4 | Load errors not in line order | Edge data test |
| 8 | 5 | Arc elasticity divided by zero for near-equal prices | Code review, then a test |
| 9 | 6 | Solver returned -50% silently when price cannot depend on yield | 10,000-bond stress test |
| 10 | 8 | Huge numbers like `1e999999999` accepted from files | Input review, then a test |
| 11 | 10 | Benchmark thread counts not exact (caller-runs) | Impossible-looking speedup |
| 12 | 12 | Docker build downloaded too much and had no retry; failed on HTTP 429 | Failed CI run |

## Entry template

```
### Entry N
Phase:
Tool: Claude Code (model ...)
What the AI produced:
What was wrong:
How it was found:
Root cause:
Fix:
Lesson:
```

## Entries

### Entry 1
Phase: 0 (project setup)
Tool: Claude Code (model Claude Sonnet 5.5)
What the AI produced: A `pom.xml` with the Enforcer rule `requirePluginVersions`, assuming the Spring
Boot parent pinned every default plugin.
What was wrong: `maven-site-plugin` was not pinned. Maven was taking its version from built-in defaults.
How it was found: The first `./mvnw -B verify` failed in the Enforcer rule.
Root cause: Wrong assumption about what the parent POM manages.
Fix: Pinned `maven-site-plugin` 3.12.1 in `pluginManagement`.
Lesson: Do not assume pinning is complete. Let the build prove it.

### Entry 2
Phase: 1 (day counts)
Tool: Claude Code (model Claude Opus 5.5)
What the AI produced: A test asserting that under 30E/360 the half-year from 31 Aug 2026 to
28 Feb 2027 is exactly 0.5 years. This repeats the build plan's claim that a regular 30/360 coupon
is always exactly `face x rate / f`.
What was wrong: Under 30E/360 the start day 31 becomes 30, but the end day 28 stays 28, so the
period is `180 - 2 = 178` days, not 180. The claim only holds when no February month end is
involved.
How it was found: Checked the expected values by hand before the first test run. The test was fixed
before it ran.
Root cause: Treating "30/360 months are all 30 days" as true for February. Without the special
February rule, the last day of February counts as day 28 or 29.
Fix: Used a period without a February month end for the 0.5 check. Added the test
`februaryEndPeriodIsShort`, which pins 178 and 183 days. Recorded the effect in DECISIONS D7.
Lesson: Check day count claims on month-end dates, especially February, before relying on them.

### Entry 3
Phase: 3 (rule check)
Tool: Claude Code (model Claude Opus 5.5)
What the AI produced: In Phase 1, `ThirtyE360` used `Math.min(day, 30)` to cap the day of month.
What was wrong: The project rule is StrictMath only in the core, never `Math`. `Math.min` on whole
numbers gives the right answer, but it breaks the rule that reviewers can check by searching.
How it was found: A new test, `ArchitectureRulesTest.corePackagesUseStrictMath`, was added before
the pricing code. It failed on its first run and named the two lines.
Root cause: A habit (`Math.min` as a shortcut) won over the project rule. The rule was only
written down, not tested.
Fix: Replaced it with two `if` statements, the same style as `Thirty360BondBasis`. The rule is
now enforced by a test.
Lesson: Turn every written rule into a test, then it cannot drift.

### Entry 4
Phase: 3 (pricing)
Tool: Claude Code (model Claude Opus 5.5)
What the AI produced: `PricingEngine` computed the accrued and settlement amounts for the real face
value by scaling the already rounded per-100 prices.
What was wrong: For 1,000,000 face, 6%, 55 days of 30/360, it reported 9,166.67 instead of
9,166.666667. The rounding error of the per-100 value (up to 0.0000005) is multiplied by
face / 100.
How it was found: Writing the expected value of the test `accruedForFace` by hand
(`1,000,000 x 0.06 x 55 / 360`), before running it.
Root cause: Rounding in the middle of a calculation instead of only at the output.
Fix: The engine keeps the full-precision accrued and dirty values and scales those. See DECISIONS D27.
Lesson: Round once, at the very end, and compute every reported number from unrounded inputs.

### Entry 5
Phase: 3 (pricing)
Tool: Claude Code (model Claude Opus 5.5)
What the AI produced: `RiskCalculator` summed present values without checking the result, while
`TimedCashFlows.dirtyPrice` did check it.
What was wrong: For a 100-year bond priced at a yield of -99.9999%, the price overflowed to
infinity. The engine then failed with a raw `NumberFormatException` from `new BigDecimal(Infinity)`
instead of a clear `YIELD_OUT_OF_RANGE` error.
How it was found: The edge case test `PricingEdgeCaseTest.yieldNearMinusF` failed.
Root cause: Two code paths sum present values, and only one had the safety check.
Fix: Made the check a shared method, `TimedCashFlows.requireFinitePrice`, and called it from
`RiskCalculator`.
Lesson: When two paths compute the same thing, they need the same guards. Test the extreme inputs.

### Entry 6
Phase: 3 (yield solver)
Tool: Claude Code (model Claude Opus 5.5)
What the AI produced: The solver stopped when `|price error| < 1e-12 x target price`, exactly as
the build plan specifies.
What was wrong: A random bond two days from maturity solved to a yield 1.6e-10 away from the true
yield, breaking the 1e-10 round-trip invariant. Near maturity the price hardly moves with yield,
so a small price error does not mean a small yield error.
How it was found: `PricingInvariantsTest.yieldRoundTrip` failed on random bond R304 (12-day life,
settled 2 days before maturity).
Root cause: The stop rule measured the error in price, but the answer is a yield. Error in yield is
about price error divided by the slope, which is tiny for short bonds.
Fix: The solver also requires the Newton estimate of the yield error, `|price error / slope|`, to be
below 1e-12. A new unit test, `flatFunctionNeedsXTolerance`, shows the problem on a flat function.
See DECISIONS D24.
Lesson: Check convergence in the units of the answer. Random out-of-sample tests found what the
hand-made examples could not.

### Entry 7
Phase: 4 (market data loaders)
Tool: Claude Code (model Claude Opus 5.5)
What the AI produced: Loaders that collect errors in two passes: the CSV reader first reports
malformed rows (quoted fields, wrong column count), then the loader adds errors for rows with bad
values. `LoadResult` documented its errors as "in file order".
What was wrong: The errors were not in file order. Line 7 and line 9 came before line 3, because
each pass appended its own errors. A user fixing a file from top to bottom would be misled.
How it was found: `EdgeCaseDataTest.bondErrors` expected the messages in line order and failed;
every message was right, only the order was wrong.
Root cause: Two producers wrote into one list, and nothing restored the order the documentation
promised.
Fix: `LoadResult` sorts its errors by line number (a stable sort) in its constructor, so every
loader gets it for free.
Lesson: When a class documents an ordering, enforce it in that class, not in each caller.

### Entry 8
Phase: 5 (demand elasticity)
Tool: Claude Code (model Claude Sonnet 5.5)
What the AI produced: The arc elasticity grouped prices in a `TreeMap<BigDecimal, ...>`, so two
prices that are different decimals but the same `double` stayed separate.
What was wrong: The midpoint formula then divided by a price change of 0 and produced NaN. The
engine failed with `IllegalStateException` ("not a finite number") instead of a result.
How it was found: Reviewing the code while writing the docs. A new test,
`arcPricesEqualAsDoubles`, reproduced it before the fix.
Root cause: The grouping used decimal equality while the formula used double arithmetic.
Fix: The map compares prices by their double value, so such prices are averaged together.
Lesson: Grouping and arithmetic must use the same idea of equality.

### Entry 9
Phase: 6 (stress test)
Tool: Claude Code (model Claude Opus 5.5)
What the AI produced: The yield solver from Phase 3, which brackets the root between -0.5 and 2.0
and returns a bracket end when the price error there is exactly zero.
What was wrong: Under 30/360, settlement on the 30th with the last payment on the 31st leaves 0 days,
so the price equals the last cash flow at every yield. For such a bond at clean price 100, the
engine returned a yield of -50% with 0 iterations and no error: a silent wrong number.
How it was found: `StressTest.tenThousandBondsPassInvariants` failed on random bond R6611
(monthly, 30E/360, settled 30 Mar 2014, maturing 31 Mar 2014): the price did not fall when the
yield rose. A pinned test, `PricingEdgeCaseTest.noTimeLeftUnderThirty360`, then showed the -50%.
Root cause: The solver assumed price always changes with yield. With 0 time left it does not, so
"price error is zero at the bracket end" did not mean "this is the yield".
Fix: `TimedCashFlows.dependsOnYield()` reports this case, and the yield solver refuses it with
YIELD_OUT_OF_RANGE and a clear message. Invariants 3 to 5 are checked only where they apply, and
the test checks the refusal otherwise. See DECISIONS D49.
Lesson: Large random tests find day count corners that hand-made examples miss. A solver must
check that the problem has a unique answer before it reports one.

### Entry 10
Phase: 8 (input handling)
Tool: Claude Code (model Claude Sonnet 5.5)
What the AI produced: In Phase 4, the CSV reader parsed numbers with `new BigDecimal(text)` and
accepted any size.
What was wrong: `1e999999999` loaded as a face value or price. It is a few bytes of text, but
writing it out or adding it to another number needs about a gigabyte, so one bad row could crash a
run with OutOfMemoryError.
How it was found: A review of untrusted input before writing the API. The test
`CsvReaderTest.absurdExponents` confirmed the loader accepted it.
Root cause: Parsing was checked for "is it a number" but not "is it a sensible number".
Fix: `NumberLimits` allows at most 30 digits before and after the point, used by the CSV reader.
The API uses `@Digits` with the same limits. See DECISIONS D63.
Lesson: Validate the size of untrusted numbers, not only their syntax.

### Entry 11
Phase: 10 (benchmarks), also affecting a Phase 6 test
Tool: Claude Code (models Claude Sonnet 5.5 and Claude Opus 5.5)
What the AI produced: A throughput benchmark with a thread pool of N threads and a queue of 64, and
earlier a determinism test built the same way with a queue of 16.
What was wrong: The pool uses `CallerRunsPolicy`. With 391 chunks and a queue of 64, the submitting
thread also priced chunks, so the "1 thread" row used up to 2 threads. The first results showed
2 threads slower than 1 (speedup 0.90).
How it was found: The impossible-looking speedup in the first `benchmarks/RESULTS.md`.
Root cause: Back-pressure design was forgotten when using the pool to measure thread counts.
Fix: The benchmark and the determinism test size the queue to hold every chunk. The second run
showed speedup rising with threads. See DECISIONS D73.
Lesson: When a result looks wrong, check the measurement before blaming the machine.

### Entry 12
Phase: after Phase 12 (Docker build)
Tool: Claude Code (model Claude Sonnet 5.5)
What the AI produced: A Dockerfile with a separate `mvn dependency:go-offline` step and no retry.
What was wrong: That step downloads far more than the jar needs, including test libraries, and a
single refused download failed the whole image build. Maven Central answered
`429 Too Many Requests` and `make run` failed in CI.
How it was found: A CI run on the main repository failed; the same commit passed in a parallel run.
Root cause: More downloads than necessary, and no handling of a temporary refusal.
Fix: One `mvn package` step, tried up to 3 times with a wait. The retry script was tested with a
fake `mvn` that fails a set number of times. This lowers the risk but cannot remove it.
Lesson: A build that depends on a public server must expect that server to say no sometimes.
