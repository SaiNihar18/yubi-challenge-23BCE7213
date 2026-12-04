# Benchmark results

Written by `make bench`. Date: 2026-12-04.

## Machine

- CPU: 12th Gen Intel(R) Core(TM) i5-1240P
- Logical cores: 16
- RAM: 17 GB
- OS: Windows 11 10.0 amd64
- Java: OpenJDK 64-Bit Server VM 21.0.13.1
- JVM flags: none (JVM defaults)
- Max heap: 4024 MB

## Single pricing latency (one thread, microseconds)

Price from yield: price, accrued interest, risk measures and rounding. 100000 measured calls after 20000 warm-up calls.

| Case | p50 | p95 | p99 | max |
|---|---|---|---|---|
| 10-year semi-annual (20 cash flows), schedule ready | 18.5 | 38.1 | 79.0 | 6105.1 |
| 10-year semi-annual (20 cash flows), including schedule build | 100.6 | 171.6 | 337.5 | 5139.8 |
| 30-year monthly (360 cash flows), schedule ready | 234.0 | 322.7 | 495.2 | 7296.9 |
| 30-year monthly (360 cash flows), including schedule build | 534.3 | 792.7 | 1041.6 | 11049.9 |

## Yield from clean price (solver)

Clean prices from 85 to 115. Time includes accrued interest, solving, risk and rounding.

| Case | mean time (us) | mean iterations | max iterations |
|---|---|---|---|
| 10-year semi-annual | 71.7 | 3.68 | 4 |
| 30-year monthly | 375.9 | 3.74 | 4 |

## Batch throughput

100000 items made by repeating the 30 sample quotes (20 bonds, clean prices and yields, some with a curve and z-spread), chunk size 256. Median of 5 runs after 2 warm-up runs.

| Threads | median time (ms) | pricings per second | speedup |
|---|---|---|---|
| 1 | 3309 | 30219 | 1.00 |
| 2 | 2036 | 49121 | 1.63 |
| 4 | 1338 | 74727 | 2.47 |
| 16 | 825 | 121274 | 4.01 |

## Limits of this method

- A simple harness, not JMH. JIT compilation and garbage collection can affect results.
- A laptop with other programs running (editor, language server) and variable clock speed.
- Latency includes the cost of `System.nanoTime` itself, and its timer resolution.
- `max` is usually a garbage collection or scheduling pause, not pricing work.
- Throughput covers pricing only: no file, network or database time.
- This CPU mixes fast and efficiency cores, so speedup is not expected to be linear.
- The queue was sized so the submitting thread does no pricing and thread counts are exact. With the default queue of 64 it also prices when the queue is full.
