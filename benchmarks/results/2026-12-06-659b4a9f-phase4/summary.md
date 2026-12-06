# Phase 4: region tick threads 1 vs 2, split load (2 regions, 2400 cows total)

Per-region values over a 1m window, 3 runs x 2 regions per configuration. i5-6500, 4 cores.

| threads | n | mean MSPT avg | p50 avg | p95 avg | p99 avg | max of max |
|---|---|---|---|---|---|---|
| 1 | 6 | 8.54 | 8.14 | 15.46 | 19.62 | 81.11 |
| 2 | 6 | 7.97 | 6.79 | 16.53 | 22.40 | 107.20 |
