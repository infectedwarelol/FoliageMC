# FoliageMC compared with Canvas

FoliageMC is Canvas 26.3 plus FoliageMC patches. Everything Canvas does, FoliageMC does unchanged unless listed here.

| Area | Canvas | FoliageMC |
|---|---|---|
| Brand, jar name | Canvas | FoliageMC; still reports Canvas-compatible brand for clients and plugins checking it |
| Config | Canvas configs | Canvas configs plus `config/foliagemc/` (versioned, validated, migrations) |
| Metrics | Folia `/tps` | plus per-region p50/p95/p99, EWMA tick time, utilisation via `/foliagemc regions` |
| Legacy `BukkitScheduler` | throws `UnsupportedOperationException` | same by default; optional routing to Folia schedulers with per-plugin cap and diagnostics |
| Tick budget | none | observe-only over-budget counter, off by default |
| Waypoints (locator bar) | per-move array and per-player lambda allocations | fewer allocations per move, same packets (see phase 8 report) |
| Chunk lanes | none | none (not built; no measured cost) |
| Region thread count default | 1 on 4-core hosts | unchanged |

Performance against Canvas: see `docs/reports/phase-8.md` and `docs/reports/phase-9.md`. Only measured differences are claimed; anything else is not measured.
