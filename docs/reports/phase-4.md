# Phase 4 report: region scheduling

## What changed

- No server code change. `benchmarks/scripts/run-scenario.sh` gained a `split` scenario (two pens 4000 blocks apart, two regions) and `REGION_THREADS` to set `threaded-regions.threads`.

## Experiment

Phase 1 showed Canvas picks 1 tick thread on 4-core hosts (`TickRegions.getTickThreads`). Candidate change: default to 2 threads on such hosts.

Raw data and table: `benchmarks/results/2026-12-06-659b4a9f-phase4/summary.md`.

| threads | samples | mean MSPT | p50 | p95 | p99 | worst tick |
|---|---|---|---|---|---|---|
| 1 | 6 | 8.54 | 8.14 | 15.46 | 19.62 | 81.11 |
| 2 | 6 | 7.97 | 6.79 | 16.53 | 22.40 | 107.20 |

Result: no clear gain. Mean and p50 drop slightly with 2 threads, but p95, p99 and worst tick get worse. One thread was only about 30% busy with two regions, so there was little queueing for a second thread to remove, and with 4 cores the second tick thread competes with chunk workers, netty, and GC. Per the phase rule, no change ships.

Not changed, with reason:
- Scheduling fairness and heavy/light imbalance: no starvation observed; every region held 20 TPS.
- Merge/split churn: no measurement shows cost (regions were stable in all runs).

## Inspection, audit, build

- No code change; Phase 3 inspection status stands (0/0).

## Tests

- Benchmark runs only (6 runs).

## Risks and open questions

- Hosts with more cores or regions that saturate one thread may benefit from more threads; owners can already set `threaded-regions.threads`. Not measured here.

## unverified

- Whether `WORK_STEALING` or `EDF` schedulers change tail latency on this host (not run).

## Decisions

- See `docs/decisions.md` (P4).
