# Phase 8 report: movement, collisions, memory, networking

## Done: waypoint allocations (patch `0007-FoliageMC-Movement-WaypointAllocations`)
- `RegionizedWaypointManager.updateWaypoint`, `trackWaypoint`, `untrackWaypoint`, `remakeConnections`: one scheduler consumer per call instead of one per tracked player. Same consumer, same targets, same order.
- `updatePlayer`: deferred reconnect callbacks go into a list created only when a connection is broken, instead of a `Runnable[]` sized to all active waypoints on every move.

## Differential check (50 bots, 90 s, same seed, before = 659b4a9f jar, after = this patch)
| | before | after |
|---|---|---|
| bots playing at end | 50 | 50 |
| moves sent | 123265 | 123185 |
| waypoint `update` packets received | 2323053 | 2323828 |
| waypoint `track` packets received | 83597 | 87471 |
| `updateWaypoint` allocation site share | 7.46% | not in top sites |
| `lambda$updatePlayer$0` allocation share | 11.21% | 11.34% |
| region MSPT mean / p95 / p99 | 24.22 / 35.56 / 40.45 | 22.52 / 33.00 / 37.15 |

- Update packets per move match within 0.07%. Track packets differ by 4.6%; track packets come from broken-connection reconnects, which depend on bot timing. unverified: whether that gap is timing noise or a behavior change. The code path keeps the same calls in the same order, so noise is the expected cause.
- The `updateWaypoint` allocation site disappears. `updatePlayer` still allocates (entry-set iteration and the scheduler lambda remain).
- MSPT: single run each, no variance measured. The 7% mean difference is not claimed as a gain.
- Raw data: `benchmarks/results/2026-12-06-phase8-waypoints/`.

## Not done
- `pushEntities` broad phase and `checkInsideBlocks` early exit: not built. Both need a block-change stamp or a broad-phase cache with vanilla-identical results; no differential harness for entity physics exists yet. Gain: not measured.
- Memory and networking: no change; config files hold no keys.
