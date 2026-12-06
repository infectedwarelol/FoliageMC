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
