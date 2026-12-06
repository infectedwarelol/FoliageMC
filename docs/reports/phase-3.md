# Phase 3 report: foundation

## What changed

- `canvas-server/paper-patches/features/0002-FoliageMC-Rebrand.patch`: FoliageMC brand name/id fallback in `ServerBuildInfoImpl`; Canvas brand id still accepted by `isBrandCompatible`.
- Root `build.gradle.kts`: FoliageMC jar manifest (`Brand-Name FoliageMC`, `Brand-Id foliagemc:foliagemc`, vendor Jules), artifact name `foliagemc-paperclip-<version>.jar`, `printFoliageInspectClasspath` task.
- `canvas-server/minecraft-patches/features/0006-FoliageMC-Foundation-Hooks.patch`: config bootstrap in `Bootstrap`, `/foliagemc` registration in `Commands`, per-region `TickLoadEstimator` recorded at the end of `RegionScheduleHandle.runTick`.
- `io.foliagemc.config`: typed keys, validation, versioned migrations, restart-only keys, nine files under `config/foliagemc/`.
- `io.foliagemc.metrics`: `TickTimeSummary` (mean, p50, p95, p99, max from Folia's existing per-region tick windows), `TickLoadEstimator` (EWMA, single writer per region handle, volatile reads), `MetricsCollector`.
- `io.foliagemc.command.FoliageCommands`: `version|reload|status|regions|chunks|lanes|scheduler|threads|memory|profiler|diagnostics`, permission `foliagemc.command.<sub>`; `profiler` forwards to bundled spark.
- `README.md` rewritten; `.github/FUNDING.yml` and `.github/ISSUE_TEMPLATE/` removed; `.github/workflows/build.yml` builds and tests on push to `main`; `inspect.sh` added.

## Inspection, audit, build

- `./inspect.sh`: 0 errors, 0 warnings (comment/synchronized/TODO scan, `compileJava`, `javac -Xlint:all -Werror` on `io.foliagemc`, FoliageMC tests).
- Build and boot: jar builds, `This server is running FoliageMC version 26.3-DEV-...`, bots join, `stop` exits.
- CI: first run built the jar on GitHub and failed only because no tests existed yet; tests added in the next commits.

## Tests

- `ConfigLoaderTest` (9): defaults written, owner values preserved, invalid values rejected without rewriting, ordered migrations, newer file version untouched, restart-only keys on reload, unparsable file untouched, invalid specs rejected.
- `MetricsTest` (5): nearest-rank percentiles, empty/single, EWMA convergence, negative durations ignored, 50 seeded random comparisons.
- Manual: all 11 subcommands run from console on a live server.

## Measurements

- not measured: per-tick overhead of `TickLoadEstimator.record` (three volatile writes and one config read per region tick); expected negligible, measured with the Phase 4 benchmarks.

## Risks and open questions

- Configurate 4.2.0 YAML loader does not write per-node comments; key descriptions go into the file header instead.
- Canvas startup line "You are running a development version of Canvas" still names Canvas; it lives in Canvas's own `GlobalConfiguration` and is left unchanged.

## unverified

- None beyond Phase 1/2 lists.

## Decisions

- See `docs/decisions.md` (P3).
