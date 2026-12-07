# Decisions log

Decisions made without the owner present. One line each: date, phase, decision, reason.

- 2026-12-06 P1: Reset local `main` to `origin/main` (846f94a9, a full Canvas 26.3 copy); the two earlier local docs-only commits are kept on local branch `backup-old-docs`, never pushed. Reason: remote was force-reset to an unrelated history and the prompt says to build on top of existing remote commits.
- 2026-12-06 P1: Base commit equals `upstream/main` (0 behind, 0 ahead); no merge needed. Reason: verified with `git rev-list --count`.
- 2026-12-06 P1: Build task names are `applyAllPatches`, `createPaperclipJar`, `rebuildAllServerPatches` (not `applyPatches`/`createMojmapPaperclipJar`). Reason: those names do not exist in this paperweight fork (weaver 2.5.2); taken from `README.md` and `.github/workflows/test-pr.yml`.
- 2026-12-06 P1: `maven.canvasmc.io` returned HTTP 522 for `io.canvasmc.httpclient:httpclient:1.0.1` all session. Workaround is local only: built the artifact from `CraftCanvasMC/JavaAPIClient` (group/version from its `gradle.properties`) into `~/.m2`, and swapped `maven(canvasMavenPublicUrl)` for `mavenLocal()` in the working copy of `build.gradle.kts`. That edit is never committed. Reason: upstream outage; the repo build itself is unchanged.
- 2026-12-06 P1: Profiling uses JDK Flight Recorder (`settings=profile`) plus `benchmarks/scripts/jfr_summary.py`, not spark uploads. Reason: spark's viewer uploads profiles to an external service; JFR stays local and gives both CPU and allocation samples. Spark stays bundled and usable by owners.
- 2026-12-06 P1: Player load uses a dependency-free raw-protocol Node bot (`benchmarks/bot/bot.js`) that reads packet IDs from the server's own `--reports` output. Reason: `minecraft-protocol` 1.68.0 (latest) only supports up to 26.1 (protocol 775) and fails decoding 26.3 (protocol 777) login packets.
- 2026-12-06 P1: Benchmarks on this machine (i5-6500, 4 cores, no SMT, 15 GiB RAM) run bots and server on the same host. Reason: only host available; results label this contamination.
- 2026-12-06 P2: Work order follows measured cost: movement/waypoints and entity broad phase first among optimizations; lanes and tick budget are off by default and lowest priority. Reason: block entities were ≤0.4% CPU and no load ran below 20 TPS.
- 2026-12-06 P2: Sync BukkitScheduler tasks route to the global region scheduler. Reason: it is the only Folia context with main-thread-like semantics for global state; world access stays guarded by existing TickThread checks.
- 2026-12-06 P2: Cross-region writes are rejected, not emulated as pending writes. Reason: listed edge cases (conflicting writers, ownership transfer, inventories) cannot be represented without returning guessed state.
- 2026-12-06 P3: Manifest, brand, and artifact name are set from the tracked root `build.gradle.kts` instead of editing Canvas's `build.gradle.kts.patch`. Reason: Canvas patches are never edited; Gradle lets the root project override the jar manifest and `bundlerJarName`.
- 2026-12-06 P3: Builds without `BUILD_NUMBER` report a local build and never query Canvas's download API. Reason: FoliageMC has no download API; Canvas's version fetcher only calls out when a build number is set.
- 2026-12-06 P3: FoliageMC classes live as plain sources in `canvas-server/src/main/java/io/foliagemc`; only hooks into generated sources are patches. Reason: matches how Canvas keeps `io.canvasmc.canvas` and keeps patches small.
- 2026-12-06 P3: Metrics reuse Folia's per-region `TickData` windows for percentiles; only the EWMA needs a new hook. Reason: `TickData` already records every tick, and its raw data is sorted so it cannot feed an EWMA.
- 2026-12-06 P3: Patch marker comments are not added to FoliageMC hunks. Reason: owner's rule forbids code comments; patch file names (`FoliageMC-*`) identify the changes.
- 2026-12-06 P4: Kept Canvas's tick-thread default. Reason: 1 vs 2 threads on a two-region load showed no consistent gain (p95/p99 worse with 2); see `docs/reports/phase-4.md`.
- 2026-12-06 P5: `route-legacy-calls` reloads hot instead of requiring restart (design said restart). Reason: cancel/isQueued always consult the bridge, so toggling never orphans a task; a restart rule would add nothing.
- 2026-12-06 P5: 5c classification, 5e snapshot getters, 5f pending writes, and 5g event/command rerouting are not implemented; behavior stays Folia's (reject). Reason: design 4.3 rules them out as guessed state; per-plugin diagnostics counters cover the classification need.
- 2026-12-06 P5: Routed sync tasks that exceed the per-plugin cap throw to the caller. Reason: BukkitScheduler has no rejection channel; throwing plus a log line is visible, a silent drop is not.
- 2026-12-06 P6: Chunk lanes not implemented; `/foliagemc lanes` reports "not available in this build". Reason: block entities measured at 0.04–0.4% CPU (Phase 1); the gain ceiling is below measurement noise, and lanes add a new concurrency surface.
- 2026-12-06 P7: Tick budget ships as `observe` only (count over-budget region ticks); no deferral of any system. Reason: no measured load ran below 20 TPS, so deferral has no tested benefit and changes gameplay timing.
- 2026-12-06 P8: Reverted the allocation-free swept-box collision check. Reason: equivalent to vanilla in 400k-case test, but entity benchmark showed no gain beyond ~20% run-to-run noise.
- 2026-12-06 P8: Merged upstream Canvas 7b8da22 (weaver 2.5.3, resource-factory 1.5.0, Gradle 9.9.3). Reason: tooling-only update, no server code.
- 2026-12-06 P8: Added `networking.yml locator-bar.update-interval-ticks` (default 1 = vanilla). Reason: on the SMP test server, 500 players made every movement update every other player's locator bar (O(players²) per tick, ~75% of region CPU, 5 s+ watchdog stalls). The throttle caps broadcasts and refreshes per player and always delivers the pending update when the interval passes. Default stays vanilla; large servers set 4–5.
- 2026-12-06 P9: The SMP panel server (Ryzen 9 9950X) is the main benchmark host. Tests run on a copy of its world (`bench-world`), pre-generated with Chunky to a 3000-block radius so results measure server load, not first-time world generation.

## Spawning nearest-player lookup (patch 0010)
- The SMP campaign showed NaturalSpawner's per-attempt scan of all region players as the top hot spot at 100+ players.
- Chosen: region NearbyPlayers SPAWN_RANGE lookup first; the full scan runs only when no player is within 128 blocks. Exact for every threshold the callers use (24 blocks, 128-block despawn distance).
- Rejected: per-chunk per-tick distance cache, because it changes spawn results near those thresholds.
- Benchmark soaks run with JFR off: a 60 min JFR recording made the server process exit at ~24 min, twice.
