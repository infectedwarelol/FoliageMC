# Phase 5 report: plugin compatibility

## Done
- 5a BukkitScheduler routing: `io.foliagemc.compat.FoliaSchedulerBridge`, `FoliaSchedulerBackend`, patch `0003-FoliageMC-Compat-SchedulerRouting`. Off by default (`scheduler.yml bukkit-scheduler.route-legacy-calls`).
- Per-plugin cap (`max-pending-per-plugin`, default 10000) bounds the routed queue.
- `callSyncMethod().get()` on a tick thread fails fast instead of blocking a region.
- Plugin disable cancels routed tasks before Folia's own cancellation.
- 5b diagnostics: per-plugin counters (sync, async, executed, failed, rejected) in `/foliagemc diagnostics`.
- `docs/plugin-compatibility.md`.

## Not done (decided, see decisions.md)
- 5c automatic classification, 5d per-plugin strategy switch, 5e snapshot getters, 5f pending writes, 5g event/command rerouting: Folia's reject behavior kept.

## Tests
- `FoliaSchedulerBridgeTest` (9): routing/timing, one-shot cleanup, cancel of repeating task, `cancelAll` isolation, disabled plugin, exception handling, overflow rejection and slot reuse, backend failure releases slot, 4-thread submit/cancel race with consistent counts.
- All `io.foliagemc` tests pass; `inspect.sh` 0 errors, 0 warnings.

## Not measured
- In-server run with a real legacy-scheduler plugin: not measured. unverified: end-to-end routing with a live plugin jar.
- Overhead of routing: not measured (one `ConcurrentHashMap` put/remove per task).
