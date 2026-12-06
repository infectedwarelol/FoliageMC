# Limitations

- Development builds only. No release, no download API, no update checker.
- Built and tested on one host (i5-6500, 4 cores). Behavior on many-core hosts: not measured.
- Legacy plugin support covers `BukkitScheduler` only, and only when `route-legacy-calls` is on. Cross-region reads and writes are rejected (Folia behavior). No snapshot reads, no queued writes.
- `callSyncMethod(...).get()` on a tick thread throws when routing is on.
- Routed async tasks use wall-clock 50 ms ticks, not server ticks.
- Chunk lanes (parallel block-entity ticking inside a region): not built. Measured cost they would target was ≤0.4% CPU.
- Tick budget: observe mode only (counts long region ticks). Nothing is ever deferred.
- Entity collision / `checkInsideBlocks` optimizations from the design: not built (see `docs/reports/phase-8.md`).
- Memory and networking config files exist with no keys.
- Benchmarks run bots and server on the same host; numbers include that contamination.
- All Folia and Canvas limitations apply (disabled APIs, scoreboard limits, plugin requirements).
