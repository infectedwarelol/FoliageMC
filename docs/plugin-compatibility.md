# Plugin compatibility

FoliageMC runs Folia's region threading. Plugins written for Paper's single main thread break in predictable ways. FoliageMC handles one class of breakage (legacy `BukkitScheduler` use) and rejects the rest with clear errors instead of guessing.

## What each legacy pattern does

| Pattern | Folia / Canvas | FoliageMC (routing off, default) | FoliageMC (routing on) |
|---|---|---|---|
| `runTask`, `runTaskLater`, `runTaskTimer` (sync) | `UnsupportedOperationException` | same as Folia | runs on the global region scheduler |
| `runTaskAsynchronously`, `...LaterAsynchronously`, `...TimerAsynchronously` | `UnsupportedOperationException` | same as Folia | runs on Folia's async scheduler, 50 ms per tick |
| `callSyncMethod(...).get()` from a tick thread | blocks or fails | same as Folia | `IllegalStateException` naming the plugin; never blocks a region |
| `cancelTask`, `cancelTasks`, `isQueued`, `isCurrentlyRunning` | Folia behavior | same | work for routed tasks |
| Reading entity/block state owned by another region | `IllegalStateException` from thread checks | same | same |
| Writing world state owned by another region | `IllegalStateException` | same | same |
| Events fired on the owning region thread | Folia behavior | same | same |
| Commands run on the global region or the sender's region | Folia behavior | same | same |

## Turning routing on

`config/foliagemc/scheduler.yml`:

```yaml
bukkit-scheduler:
  route-legacy-calls: true
  max-pending-per-plugin: 10000
```

Both keys reload with `/foliagemc reload`. Turning routing off stops new routing; tasks already routed keep running until cancelled or until their plugin disables.

## Limits

- Sync tasks run on the global region thread. That thread owns global state (time, weather, player list, console commands), not chunks or entities. A task that touches a block or entity still throws Folia's thread-check exception. Fix: use `RegionScheduler`, `EntityScheduler`, or `Bukkit.getRegionScheduler().execute(plugin, location, ...)`.
- Each plugin may hold at most `max-pending-per-plugin` routed tasks. Past that, scheduling throws `IllegalStateException` and logs a warning naming the plugin. No unbounded queue exists.
- Disabled plugins: routed tasks are cancelled on disable; a task that fires after its plugin was disabled is dropped.
- Exceptions in a routed task are logged to the plugin's logger; repeating tasks keep repeating, as on Paper.
- Async timing is wall-clock (50 ms per tick), not tick-locked.

## Diagnostics

`/foliagemc scheduler` shows whether routing is on and how many routed tasks are pending. `/foliagemc diagnostics` lists per plugin: sync submitted, async submitted, executed, failed, rejected. Use it to see which plugins still rely on the legacy scheduler.

## Not provided, and why

- Snapshot reads of other regions' state: not implemented. A snapshot is stale state presented as current; returning it silently could duplicate items or desync. Rejecting is the honest result.
- Pending (queued) writes to other regions: not implemented. Conflicting writers, ownership transfer, chunk unload, and inventories have no correct merge without changing Bukkit semantics.
- Automatic per-plugin classification or strategy switching: not implemented. The diagnostics counters give the owner the same information without the server changing behavior on its own.

Migration path for plugin authors: [Folia's scheduler API](https://docs.papermc.io/folia/reference/overview) and `folia-supported: true` in `plugin.yml`.
