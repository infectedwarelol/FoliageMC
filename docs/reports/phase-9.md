# Phase 9 report: benchmark harness and results

## Harness
- `benchmarks/scripts/run-scenario.sh <jar> <work-dir> <entities|split|players|idle> [count] [seconds]`: fresh server, JFR profile, `/tps`, `/foliagemc regions`, `/foliagemc status` at the end. Env: `REGION_THREADS`, `JAVA_BIN`, `HEAP`, `PORT`. Needs `packets.json` (server `--reports` output) in the work dir for bot scenarios.
- `benchmarks/bot/bot.js`: raw-protocol bots (protocol 777), now also counting waypoint packets by operation.
- `benchmarks/scripts/jfr_summary.py`: CPU and allocation shares from the JFR file.

## Results so far
| Run | Folder | Finding |
|---|---|---|
| Phase 1 baseline | `2026-12-06-846f94a9-phase1` | entities 16.94 MSPT, players 12.14 MSPT |
| Phase 4 threads | `2026-12-06-659b4a9f-phase4` | 1 vs 2 tick threads: no consistent gain |
| Phase 8 waypoints | `2026-12-06-phase8-waypoints` | one waypoint allocation site removed; MSPT change within single-run noise |

## Limits
- One host, bots on the same host, single runs. Variance: not measured.
- No comparison against stock Canvas beyond the before jar (Canvas + FoliageMC Phase 3 hooks).
