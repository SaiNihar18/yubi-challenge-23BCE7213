# Architecture

BondForge is a **modular monolith**: one deployable Spring Boot application with strict package
boundaries. The pricing math is a **pure Java core** with no Spring, JDBC or Jackson; a test
(`ArchitectureRulesTest`) fails the build if that rule is broken, or if a core file uses `Math`
instead of `StrictMath`.

## 1. Layers

```mermaid
flowchart LR
  U[Client or Swagger UI] --> API[api: controllers, request types, error mapping]
  CLI[evaluation: one-command run] --> BATCH
  API --> SVC[service: use cases]
  SVC --> BATCH[batch: fixed thread pool]
  SVC --> ITEM[batch.ItemPricer]
  BATCH --> ITEM
  ITEM --> CORE[core engine: pure Java]
  SVC --> REPO[persistence: explicit SQL]
  CLI --> REPO
  REPO --> DB[(PostgreSQL 16)]
  CSV[marketdata: strict CSV loaders] --> CLI
```

| Package | Role | Spring? |
|---|---|---|
| `domain` | Records and enums: `BondTerms`, `CashFlow`, `Schedule`, `PricingResult`, `Quote` | no |
| `error` | `BondForgeException` and `ErrorCode` | no |
| `calendar` | Weekend and holiday calendars, business day conventions, T+n settlement | no |
| `daycount` | `DayCounter` interface, one class per convention, `DayCounters` factory | no |
| `schedule` | `ScheduleGenerator`, `TimedCashFlows` (cash flows with their times) | no |
| `numeric` | `BracketedNewtonSolver`, `Rounding`, `NumberLimits` | no |
| `pricing` | `PricingEngine` facade, `AccruedInterestCalculator`, `YieldSolver` | no |
| `risk` | `RiskCalculator`: durations, convexity, DV01, yield elasticity | no |
| `curve` | `YieldCurve`, `CurveValidator`, `CurvePricer`, `ZSpreadSolver`, `CurveSet` | no |
| `demand` | `ElasticityCalculator` and its result types | no |
| `marketdata` | Strict CSV reader and loaders reporting `file:line: reason` | no |
| `batch` | `BatchPricingService`, `ItemPricer`, pool factory | no |
| `service` | Use cases: bonds, curves, single pricing, stored batch runs | yes |
| `persistence` | Repositories with explicit SQL (`JdbcClient`, batch inserts) | yes |
| `api` | REST controllers, request records, RFC 7807 error handler | yes |
| `evaluation` | The one-command run: evaluate, self check, write files, exit code | yes |
| `config` | Settings and wiring | yes |

Dependencies only point downwards: `pricing` uses `risk` and `schedule`; `schedule` uses
`daycount`, `calendar` and `domain`. There are no package cycles.

## 2. What happens on `POST /api/v1/pricing/price`

1. Jackson reads the JSON into `PriceRequest`; Bean Validation checks fields (unknown fields,
   oversized numbers and control characters are refused).
2. `BondChoice.toRef()` checks "exactly one of bondId or bond" and "exactly one of tradeDate or
   settlementDate", and builds `BondTerms`, which checks every bond rule.
3. `SinglePricingService` loads the stored bond or curve **only if one is named** (one query each).
4. `ItemPricer.prepare` finds the holiday calendar, computes settlement (T+lag business days),
   builds the schedule and picks the curve (latest on or before settlement, then age check).
5. `PricingEngine.priceFromYield` computes accrued interest (BigDecimal), the dirty price and risk
   in one pass over `TimedCashFlows` (double, `StrictMath.pow`), then rounds once.
6. The `PricingResult` record is written as JSON with plain decimals. Nothing is stored.

Any `BondForgeException` becomes a problem response; `GlobalExceptionHandler.statusOf` maps each
`ErrorCode` to an HTTP status with no default branch.

## 3. What happens on `make run`

1. Compose builds the image (Maven stage, then a JRE stage) and starts PostgreSQL.
2. When the database is healthy, the app starts in `evaluate` mode without a web server.
3. `InputData` loads the CSV folder; bad rows become `file:line: reason` and are skipped.
4. `Evaluation` prices every quote through `BatchPricingService`, then `InvariantSelfCheck`
   checks each result, and demand series are fitted.
5. `EvaluationStore` stores bonds, curves and the run; `ResultWriter` and `SummaryWriter` write
   `output/`. The exit code is 0 (all checks pass), 1 (an invariant failed) or 2 (nothing to price).

## 4. Concurrency

- Fixed pool, one thread per core (pricing is CPU bound), bounded queue, `CallerRunsPolicy`.
- A batch is split into chunks of 256. Each chunk task writes item i into slot i of an
  `AtomicReferenceArray`, so **output order equals input order**.
- Each item is priced independently in a fixed order of operations, so output is identical with
  1, 2 or 8 threads (`BatchDeterminismTest` compares every digit).
- Schedules are cached per batch in a `ConcurrentHashMap<BondTerms, Schedule>`.
- A failing item becomes an error entry; the rest of the batch continues.
- Time limit: waiting tasks are cancelled; unfinished slots get `BATCH_TIMED_OUT` with
  compareAndSet, so a late worker cannot change a returned result.
- Everything else shared is immutable: records, `List.copyOf`, `java.time`.

## 5. Data

PostgreSQL tables (Flyway `V1__init.sql`): `bond`, `yield_curve`, `curve_point`,
`pricing_run`, `pricing_result`, plus the index `(bond_id, created_at DESC)` for history.
Bonds and curves are immutable once stored (same content is a no-op, different content is
`CONFLICT`), so a stored result can always be reproduced. A batch run and all its rows are saved in
one transaction. An `Idempotency-Key` gives one run per key, even when requests race.

## 6. Why these choices

- **Monolith, not microservices:** one pricing call is microseconds of CPU; network hops between
  services would cost more than the work and add failure modes. Packages are already split along
  the lines a later split would follow.
- **Pure core:** the same engine serves the API, the batch run, the tests and the benchmark.
- **JDBC, not JPA:** five simple tables, explicit SQL that can be read and explained, batch
  inserts in one call, no hidden queries.
- **Single price calls write nothing:** they are the low latency path; batch runs are stored for audit.

## 7. Presenting it in 3 minutes

1. Problem: deterministic bond pricing with real conventions (section 1 of `SUBMISSION.md`).
2. One command: `make run` (section 3 above), then open `output/summary.md`.
3. Core math: schedule anchored on maturity, day counts, `w`, the bracketed Newton solver
   (`docs/BOND_MATH.md` sections 6 to 9).
4. Proof: invariants on 10,000 random bonds, parity with an independent pricer, determinism across
   threads, 13 database tests on real PostgreSQL in CI.
5. Numbers: `benchmarks/RESULTS.md`. Trade-offs and 10x plan: `SUBMISSION.md` section 7.
