# Migrating from Paper

FoliageMC is Folia-based. Moving from Paper is a move to region threading, with the same risks as moving to Folia or Canvas.

## Before switching
1. Back up the world and plugin data.
2. List plugins. For each, check `plugin.yml` for `folia-supported: true`. Without it the plugin will not load unless it is a FoliageMC-tolerated legacy case below.
3. Test on a copy of the world first.

## Plugins
- Folia-ready plugins: work as on Folia.
- Plugins that only need `BukkitScheduler`: turn on `scheduler.yml bukkit-scheduler.route-legacy-calls`. Sync tasks then run on the global region thread, which cannot touch blocks or entities. If the plugin touches the world from such a task it still fails with a thread-check error.
- Plugins that read or write entities, blocks, or inventories across regions: not supported. FoliageMC does not fake those calls.

Watch `/foliagemc diagnostics` after switching: failed and rejected counts per plugin show what still breaks.

## Configs
Paper's `paper-global.yml` and `paper-world-defaults.yml` still apply. Folia adds `regionized` settings; Canvas adds `canvas_server.yml`. FoliageMC adds `config/foliagemc/`. Canvas sets 1 tick thread on 4-core hosts; raise it only after measuring (Phase 4 found no gain on 4 cores, see `docs/reports/phase-4.md`).

## Behavior differences from Paper
- No single main thread; per-region tick timings replace global TPS (`/tps`, `/foliagemc regions`).
- Scoreboards, some global commands, and plugin APIs Folia disables stay disabled.
- Locator bar updates for players more than 332 blocks apart are probabilistic (Canvas `waypointUpdateScale`).

## Going back
Stop the server and start Paper on the same world. FoliageMC does not change the world format.
