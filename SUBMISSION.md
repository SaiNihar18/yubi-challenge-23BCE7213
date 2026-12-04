# Problem 1 - High-Precision Bond Pricing Engine

**Candidate Name:** Sai Nihar Kunala
**Institution & Roll Identifier:** VIT-AP | 23BCE7213
**GitHub Repository Link:** https://github.com/SaiNihar18/yubi-challenge-23BCE7213
**Target Commit Hash:** c2a338f

## 1. Problem Definition

Price fixed-coupon bonds exactly and reproducibly from term sheets and market data: day counts,
calendars, schedules, accrued interest, price and yield, risk, curve pricing. "Price elasticity of
demand" is covered both ways: price sensitivity to yield (duration, yield elasticity) and investor
demand, fitting `ln Q = a + b ln P` to bids to find a clearing price.

## 2. Solution Approach with Use Case

1. `make run` builds and starts PostgreSQL and the engine.
2. CSV files (bonds, quotes, curves, holidays, demand) load; bad rows are reported as `file:line`.
3. Every quote is priced in parallel; each result is self-checked.
4. Results are stored and written to CSV with a summary; the exit code reports success.
5. `make serve` exposes the same engine as a REST API.

Trade-offs: a modular monolith (a price is microseconds, network hops would dominate); a pure Java
core reused by API, batch, tests and benchmarks; explicit JDBC over JPA; single prices write
nothing, batches are stored for audit.

## 3. User Interface Design

Swagger UI at `/swagger-ui.html` with working examples, and RFC 7807 errors with codes. The
one-command run prints a results table and writes `pricing_results.csv`, `demand_results.csv` and
`summary.md`.

## 4. System Architecture & Technical Approach

Coupon dates are counted back from maturity (no drift), with end-of-month rules and stubs. Price:
`Dirty = sum CF_k / (1 + y/f)^(w + k)`, where `w` is the fraction of the current period left under
the bond's day count. Yield: bracketed Newton with bisection fallback, stopping on both price and
yield error. Curve: `DF = exp(-(z(t) + s) t)` on adjusted payment dates; z-spread solved the same
way.

Numbers: `BigDecimal` for year fractions, coupons and accrued interest; `double` with `StrictMath`
for discounting, so results are identical on every machine; rounding once, at output. Six day
counts behind one interface; immutable records; a fixed thread pool with chunked tasks; an atomic
results array; a per-batch schedule cache; PostgreSQL with Flyway and idempotent batch runs.

## 5. Invariants, Concurrency & Edge Conditions

Guaranteed and tested: identical output with 1, 2 or 8 threads; `dirty = clean + accrued` exactly;
par at coupon = yield; price falling and convex in yield; yield round trip within 1e-10; z-spread
round trip within 1e-8; schedule rules; output order equals input order; one bad item never fails a
batch; one run per idempotency key under concurrent requests; no NaN or silent wrong number.

Targeted: leap days, month ends, 30/360 day-31 rules, short and long stubs, settlement on coupon
dates and one day before maturity, negative and 150% yields, impossible prices, stale and
future-dated curves, malformed files and huge numbers. Out of sample: 10,000 seeded random bonds,
a 50,000-item batch, and an independent reference pricer agreeing within 1e-9 on 1,000 bonds.

## 6. Empirical Benchmarks & Performance Metrics

Environment: Intel Core i5-1240P laptop, 16 logical cores, 17 GB RAM, Windows 11, Java 21.0.13
(Temurin), default JVM flags; simple harness with 20,000 warm-up calls, not JMH. Data (fictional):
latency uses 30/360 bonds at 6-8% yields; the batch repeats 30 quotes on 20 bonds, some with
z-spread; median of 5 runs.

| Measure | Result |
|---|---|
| 10-year semi-annual price, p50 / p99 | 18.5 / 79.0 µs |
| 30-year monthly (360 flows), p50 / p99 | 234 / 495 µs |
| Yield solve, mean iterations | 3.7 (max 4) |
| 100,000-item batch, 1 / 16 threads | 30,219 / 121,274 per second (4.0x) |
| Cold `make run` (GitHub runner) | 2 min 5 s |

A laptop with other programs running; single-thread figures varied by more than 3x between runs.

## 7. Trade-Off Analysis & Scalability Limits

Trade-offs: exactness over speed (BigDecimal accruals, `StrictMath`); immutable data over in-place
updates; per-batch caches over a shared cache.

At 10x throughput the limits are one CPU-bound JVM (about 121,000 pricings per second measured) and
inserting every result in one transaction into one table. Remedies: stateless pricing pods behind
a load balancer, partitioned by bond; asynchronous result writes through a queue such as Kafka; a
date-partitioned results table; a shared cache such as Redis for immutable schedules and curves.

## 8. AI Assistance Audit Log

Built with Claude Code (Claude Opus 5.5 and Sonnet 5.5). `docs/AI_AUDIT_LOG.md` records twelve real
flaws. Example: the yield solver returned -50% without error for a 30/360 bond settled on the 30th
before a final payment on the 31st (zero time left). A 10,000-bond stress test found it; a guard now
refuses to solve when price does not depend on yield.
