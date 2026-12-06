# FoliageMC technical design (Phase 2)

Inputs: `docs/01-canvas-architecture.md`, `docs/02-ownership-matrix.md`, `docs/03-baseline-profile.md`. Every mechanism lists: bottleneck, why current code is expensive, change, safety argument, measurement, tradeoffs. Anything not backed by Phase 1 data is marked as such and ships off by default.

## 0. Priorities from data

| Rank | Target | Evidence |
|---|---|---|
| 1 | Per-move player work in one region (Scenario A) | `handleMovePlayer` 30.8%, waypoint manager 8.9% CPU and 22.7% of allocations, `EntityScheduler.scheduleOrExecute` 23.0% inclusive |
| 2 | Entity broad phase and per-tick block scans | `pushEntities` 23.6%, `checkInsideBlocks` 17.4%, fluid 11.7%, ~100 MiB/s allocation |
| 3 | Region thread count on small hosts | 1 tick thread on a 4-core host |
| 4 | Plugin compatibility (Bukkit scheduler) | `CraftScheduler.handle` throws for every task |
| 5 | Chunk lanes | block entities 0.04–0.4% CPU in both loads; no measured gain available |
| 6 | Tick budgeting | no overload measured at 20 TPS; diagnostic value only |

## 1. Thread model

| Pool | Owner | Default size | Cap | Notes |
|---|---|---|---|---|
| Region tick threads | Canvas `SchedulerRegistry` | Canvas formula unless `scheduler.yml` overrides | `availableProcessors()` | Phase 4 evaluates `max(1, min(cores - 1, ceil(cores / 2)))` |
| Moonrise chunk workers | Moonrise | unchanged (`cores / 2`) | unchanged | not touched |
| Lane workers | FoliageMC | 0 (lanes off) | `max(0, cores - regionThreads - 1)`, hard cap 8 | created only when lanes are enabled |
| Compatibility timer | FoliageMC | 1 daemon thread | 1 | only a timer; never runs plugin code, only hands tasks to Folia schedulers |
| Async plugin pool | Folia `FoliaAsyncScheduler` | unchanged | unchanged | Bukkit async tasks are routed there |

Sizing reads `Runtime.getRuntime().availableProcessors()` once at startup. Changes need a restart (thread pools are not resized live, matching Canvas's own warning in `TickRegions.init`).

## 2. Lanes (chunk-island parallelism)

Bottleneck: none measured (block entities ≤0.4%). Lanes are designed so the safety model is fixed before code exists, but they stay observe-only unless a workload shows real cost.

- Island: connected set of chunks whose candidate work (e.g. furnace ticks) has a writable set inside the island and a read-only halo of `reach` chunks, where `reach` is the maximum distance the operation can read (furnace: 0 chunks; it reads only its own block entity). Margin = `ceil(reach / 16) + 1` chunks so two islands' halos never overlap a writable set.
- Lifecycle: built at the start of a region tick from the region's candidate list, discarded at the end. No island survives a tick, so region merge or split (which only happens between ticks under the regionizer write lock) cannot race with an island.
- Overlap prevention: islands are built greedily on the region thread; a chunk claimed as writable by one island cannot be in another island's writable set or halo. Conflicts fall back to region-thread execution.
- Entity handoff: lanes never execute entities in the first workload; entities stay `region-thread-only` (ownership matrix).
- Barrier: the region thread submits island tasks, then waits on a counting latch with a timeout of `min(5 ms, 25% of remaining tick budget)`. This is a wait on the region's own sub-tasks, not on another region, so the "no blocking region-to-region" rule holds.
- Timeout and rollback: island work is two-phase. Phase A (lane) computes results into a per-island buffer without touching shared state. Phase B (region thread) applies buffers in deterministic chunk order and fires events. If a lane times out or throws, its buffer is discarded and that island runs on the region thread in the same tick, so every block entity ticks exactly once.
- Exactly-once: each candidate carries a tick stamp; Phase B applies only buffers whose stamp equals the current tick and marks the candidate done; the fallback loop skips done candidates.

## 3. Tick budget

Bottleneck: none measured at 20 TPS. Off by default.

- Per-region budget `tick-budget.yml: budget-ms` (default 50). Deferrable systems: none by default. Optional: random ticks and natural spawning only. Never deferrable: combat, damage, knockback, player movement, redstone, inventories, hoppers, scheduled block updates, entity ticking.
- Starvation bound: a chunk's deferred work is forced after `max-consecutive-skips` (default 3) ticks.
- Accounting: deferred-work counter per chunk and per region, exported so `/foliagemc status` can show whether MSPT moved because work was postponed.

## 4. Compatibility layer

Bottleneck: Folia rejects every `BukkitScheduler` call (`CraftScheduler.java:517`), so legacy plugins fail outright.

### 4.1 BukkitScheduler routing (5a)

- Sync tasks (`runTask`, `runTaskLater`, `runTaskTimer`, `scheduleSyncDelayedTask`, …) → `GlobalRegionScheduler`. Rationale: the global region is the only context with Paper-like "main thread" semantics for global state; it is not an owner of world chunks, so world access from these tasks still fails the existing `TickThread` checks, which is the honest outcome.
- Async tasks → `AsyncScheduler`.
- `callSyncMethod` → global scheduler plus `CompletableFuture`; the returned `Future.get()` from a region thread is rejected with a diagnostic to avoid deadlock.
- Task IDs: monotonically increasing `AtomicInteger`; `BukkitTask` wrapper holds the Folia `ScheduledTask`.
- Ownership: tasks indexed per plugin in a `ConcurrentHashMap<Plugin, Set<task>>`; `cancelTasks(plugin)` and plugin disable cancel all; repeating tasks check `plugin.isEnabled()` before each run.
- Bounds: per-plugin pending cap (`plugin-compatibility.yml: max-pending-per-plugin`, default 10000); overflow policy reject with a diagnostic naming plugin and call site.

### 4.2 Callback core

`FoliageCallbacks` submits `(target, operation, continuation)`:

- Runs operation on the owner: entity scheduler for entities, region scheduler for locations, global scheduler for global state.
- Continuation runs on the caller's context captured at submit time (entity, region location, or global).
- Cancellation: on plugin disable (listener on `PluginDisableEvent`) and when the entity scheduler reports retirement (`EntityScheduler.schedule(run, retired, delay)` retired callback).
- Errors: caught and logged to the submitting plugin's logger.
- Timeout: default 200 ticks; on expiry the continuation receives a timeout failure and a diagnostic is logged.
- Ordering: per (caller, target) FIFO because Folia schedulers run tasks for one entity or region in submission order (unverified for region scheduler across a region merge; tests must cover it).
- Bounded: global in-flight cap (`max-in-flight`, default 65536) via an `AtomicInteger` gate; overflow rejects.

### 4.3 Cross-region getters and pending writes (5e/5f)

- Synchronous getters for state owned by another region are not made blocking. Policy per plugin: `reject` (default, throws the existing Folia exception with a diagnostic) or `snapshot` for a small allow-listed set (entity location, world, health) read from an immutable snapshot published by the owning region at tick end through a volatile field, with max age `snapshot-max-age-ticks` (default 1). Older than that → reject.
- Pending writes: not emulated. Cases in the prompt's edge-case list (repeated writes, conflicting writers, disable mid-queue, world unload, ownership transfer, inventories) cannot be represented without changing Bukkit semantics, so writes from the wrong thread are rejected with a diagnostic naming plugin, operation, reason. The callback API is the migration path.

### 4.4 Diagnostics and behavior classification (5b/5c)

- Record per plugin: scheduler API calls by type, thread-check failures (`TickThread` violations) by API, cross-region access counts. Counters are `LongAdder` in a per-plugin record.
- Patterns: `legacy-sync-scheduler` → route; `legacy-async-scheduler` → route; `cross-region-read` → reject or snapshot per config; `cross-region-write` → reject. Strategy per plugin in `plugin-compatibility.yml`; never changed at runtime without a reload command.

## 5. Movement and collision (Phase 8)

### 5.1 Waypoint updates on player movement

- Bottleneck: `RegionizedWaypointManager.updatePlayer` 8.9% CPU and ~22.7% of region-thread allocation under 50 players.
- Why: each update allocates a `Runnable[]` sized to all active waypoints and a lambda via `scheduleOrExecute`, then walks every connection.
- Change: unverified until read in full in Phase 8; candidates are skipping the scheduler hop when already on the owning thread and reusing an owned callback buffer.
- Safety: must produce identical waypoint packets; differential test compares packet streams.
- Tradeoff: touches a Canvas class (via a FoliageMC feature patch).

### 5.2 Entity broad phase and per-tick scans

- Bottleneck: `pushEntities` 23.6%, `checkInsideBlocks` 17.4%, fluid 11.7%.
- Change candidates: early exit in `checkInsideBlocks` when the entity's block-aligned box did not change and no block in it changed (needs a block-change stamp; unverified feasibility), avoid `Vec3`/`AABB` allocations in hot loops.
- Safety: differential test (same seed, same inputs, compare entity positions/velocities each tick against stock code path).

## 6. Config layout and reload

Files under `config/foliagemc/`: `config.yml` (version, global toggles), `regions.yml`, `scheduler.yml`, `chunk-threading.yml`, `tick-budget.yml`, `plugin-compatibility.yml`, `memory.yml`, `networking.yml`, `diagnostics.yml`. Each has `config-version`. Unknown keys kept; missing keys added with defaults; owner values never overwritten; migrations are ordered functions `vN → vN+1`.

| Category | Hot reload |
|---|---|
| Diagnostics toggles, compatibility strategies, tick-budget toggles, thresholds | yes (`/foliagemc reload`) |
| Thread counts, lane worker count, enabling the compatibility scheduler | restart |

## 7. Tests and benchmarks

- Unit tests (JUnit 5, already used by Paper's test source set): config validation/migration, metrics (EWMA, percentiles), callback core (timeout, cancellation, ordering, bounded overflow), scheduler routing lifecycle.
- Differential tests for movement/collision changes.
- Benchmarks: `benchmarks/scripts/run-scenario.sh` scenarios entities/players with fixed seed `12345`; before/after for each change with at least 3 runs when time permits.

## 8. Self-review against prime directives

- Correctness: lanes are two-phase with region-thread apply and fallback; budgeting never defers gameplay-critical systems; compatibility never blocks a region on another region and rejects rather than guesses.
- Read before assume: every claim cites a Phase 1 file or is marked unverified.
- No fabrication: lanes and tick budget have no measured benefit, so they ship off and are reported as such.
- Locks: none planned on hot paths. The only lock in scope is Folia's existing `EntityScheduler.stateLock` (not ours).
