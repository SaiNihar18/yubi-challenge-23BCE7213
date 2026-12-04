# BondForge

A deterministic, high-throughput bond pricing engine in Java 21 and Spring Boot: day count
conventions, cash flow schedules, accrued interest, price and yield, risk measures, zero curve
pricing with z-spread, investor demand elasticity, parallel batch pricing and PostgreSQL storage.

## Quick start: one command

Needs only Docker with Compose:

```
make run
```

Without `make`:

```
docker compose up --build --exit-code-from app
```

It builds the image, starts PostgreSQL, prices every quote in `data/sample`, checks invariants on
every result, stores the run and writes:

- `output/pricing_results.csv`: one row per quote (prices, yield, durations, DV01, curve, z-spread)
- `output/demand_results.csv`: elasticity per bond
- `output/summary.md`: counts, self check result, time split, machine

The console shows a table of results, then:

```
Quotes priced: 30, errors: 0, input errors: 0
Invariant self check: PASSED
```

Exit code 0 means every self check passed, 1 an invariant failed, 2 nothing could be loaded.

**Measured:** a cold `make run` (nothing cached) took **2 min 5 s** on a GitHub Actions
`ubuntu-24.04` runner. Most of it is downloading images and libraries. A second run took 10 s.

## Plain Docker, without a database

```
docker build -t bondforge .
docker run --rm bondforge
```

This prices the sample data that is inside the image, prints the results table and the self check,
and exits. Nothing is stored. To keep the result files, add `-v "$PWD/output:/output"`.

## Run on your own data

```
make run DATA_DIR=/absolute/path/to/folder
```

The folder needs `bonds.csv` and `quotes.csv`; `curves.csv`, `holidays.csv` and `demand.csv` are
optional. Columns are described in `docs/BOND_MATH.md` section 15; see `data/sample` for examples.
Bad rows are reported as `file:line: reason` and skipped. To see error reporting: `make run-edge`.

## REST API and Swagger UI

```
make serve
```

or `docker compose -f docker-compose.yml -f docker-compose.serve.yml up --build`, then open
http://localhost:8080/swagger-ui.html. Examples there work without stored data.

```
curl -s -X POST http://localhost:8080/api/v1/pricing/price -H 'Content-Type: application/json' -d '{
  "bond": {"bondId": "DEMO", "faceValue": 100, "couponRate": 0.071, "frequency": "SEMI_ANNUAL",
           "dayCount": "THIRTY_360_BOND_BASIS", "issueDate": "2024-04-08", "maturityDate": "2034-04-08",
           "businessDayConvention": "FOLLOWING", "calendarId": "WEEKENDS"},
  "tradeDate": "2026-12-04", "yield": 0.0712}'

curl -s -X POST http://localhost:8080/api/v1/demand/elasticity -H 'Content-Type: application/json' -d '{
  "observations": [{"price": 99, "quantity": 6100}, {"price": 100, "quantity": 5080},
                   {"price": 101, "quantity": 4150}], "issueSize": 5000}'
```

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/v1/bonds` | Store bond terms (same terms again: 200, different: 409) |
| GET | `/api/v1/bonds`, `/api/v1/bonds/{id}` | List or get bonds |
| GET | `/api/v1/bonds/{id}/cashflows?tradeDate=` | Schedule, accrued and remaining payments |
| GET | `/api/v1/bonds/{id}/pricing-history?limit=` | Stored batch results, newest first |
| POST | `/api/v1/pricing/price`, `/pricing/yield` | Price from yield, yield from clean price |
| POST | `/api/v1/pricing/curve` | Price off a stored curve with a spread, or solve a z-spread |
| POST | `/api/v1/pricing/batch` | Parallel batch, stored; optional `Idempotency-Key` header |
| GET | `/api/v1/pricing/runs/{runId}` | A stored batch run |
| POST, GET | `/api/v1/curves`, `/api/v1/curves/{name}?date=` | Store or get a zero curve |
| POST | `/api/v1/demand/elasticity` | Demand elasticity and clearing price |
| GET | `/actuator/health` | Health |

Errors are RFC 7807 problem responses with a `code` such as `YIELD_OUT_OF_RANGE` or `STALE_CURVE`.

## How it works

Load, price in parallel, self check, store, write. Full flow and design: `docs/ARCHITECTURE.md`.
Every formula with worked examples: `docs/BOND_MATH.md`. Every choice: `docs/DECISIONS.md`.

## Supported conventions

| Area | Supported |
|---|---|
| Frequency | annual, semi-annual, quarterly, monthly; zero coupon |
| Day count | 30/360 Bond Basis, 30E/360, ACT/360, ACT/365 Fixed, ACT/ACT ICMA, ACT/ACT ISDA |
| Business days | unadjusted, following, modified following, preceding; weekend and holiday calendars |
| Schedule | anchored on maturity, end-of-month rule, short and long first stubs |
| Settlement | T+n business days (default T+1), or an explicit date |
| Pricing | street-convention price and yield, zero curve (linear zero rates, flat ends), z-spread |
| Risk | Macaulay and modified duration, convexity, DV01, yield elasticity |
| Demand | log-log elasticity, arc elasticity, predicted demand, clearing price |

## Testing

```
make test        # ./mvnw -B verify: all tests and the coverage check (Windows: .\mvnw.cmd -B verify)
make bench       # benchmarks, writes benchmarks/RESULTS.md
```

281 tests: unit, invariant, edge, stress, parity, integration and API. The 13 database tests need
Docker (Testcontainers) or a server given by `BONDFORGE_TEST_DB_URL`, `_USER` and `_PASSWORD`;
otherwise they skip. CI runs them on real PostgreSQL and fails if they are skipped. Building
without Docker needs JDK 21 only; the Maven wrapper pins Maven 3.9.16.

## Benchmarks

On a 12th Gen Intel Core i5-1240P laptop (16 logical cores), Java 21: one 10-year bond prices in
18.5 µs (p50) and 79.0 µs (p99); batches reach about 121,000 pricings per second on 16 threads.
Numbers vary between runs. Details and limits: `benchmarks/RESULTS.md`.

## Project structure

```
src/main/java/com/bondforge/   code (pure core: domain, calendar, daycount, schedule, numeric,
                               pricing, risk, curve, demand, marketdata, batch; plus service,
                               persistence, api, evaluation, config)
src/main/resources/            application.yml, Flyway migration
tests/                         tests and test data (the assignment asks for a top-level tests/)
data/sample, data/edge_cases   sample input and deliberately broken input
docs/                          architecture, bond math, decisions, AI audit log
benchmarks/RESULTS.md          measured performance
Dockerfile, docker-compose*.yml, Makefile, .github/workflows/ci.yml
```

## Known limitations

- Fixed-coupon bullet bonds only: no amortizing, floating rate, callable or inflation bonds.
- No ex-interest (record date) periods.
- The final period uses compound discounting; Excel and Sheets switch to simple interest there.
- The February month-end rule of some 30/360 variants is not applied.
- A first coupon date must lie on the cycle counted back from maturity; no odd last coupon.
- Holiday calendars come from `holidays.csv` at startup, not from the database. Sample holidays
  are fictional, not an official exchange calendar. All sample data is fictional.
- Benchmarks use a simple harness, not JMH.
