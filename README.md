# FoliageMC

FoliageMC is a Minecraft 26.3 server built on [Canvas](https://github.com/CraftCanvasMC/Canvas), which builds on [Folia](https://github.com/PaperMC/Folia) and [Paper](https://github.com/PaperMC/Paper). It keeps Canvas's region threading and adds measured optimizations, plugin-compatibility routing, and diagnostics. Every FoliageMC feature that changes behavior ships off by default until its tests and benchmarks pass.

Author: Jules.

Upstreams and credit: Canvas (CraftCanvasMC), Folia and Paper (PaperMC). Their copyright notices and patch headers are kept unchanged.

License: GPL-3.0, same as Canvas. See [LICENSE](LICENSE).

## Status

Development builds only. See [docs/limitations.md](docs/limitations.md) for what is and is not supported, and [docs/reports](docs/reports) for per-phase results, including measurements and null results.

## Building

Requires Git and JDK 25.

```bash
./gradlew applyAllPatches
./gradlew createPaperclipJar
```

The server jar is `canvas-server/build/libs/foliagemc-paperclip-<version>.jar`.

Other tasks:

```bash
./gradlew rebuildAllServerPatches rebuildPaperApiPatches rebuildPaperSingleFilePatches
./gradlew runDevServer
./inspect.sh
```

## Layout

- `canvas-server/minecraft-patches`, `canvas-server/paper-patches`, `canvas-api/paper-patches`: Canvas patches plus FoliageMC patches named `FoliageMC-<Layer>-<Change>`.
- `canvas-server/src/main/java/io/foliagemc`: FoliageMC classes.
- `docs/`: architecture, design, decisions, limitations, phase reports.
- `benchmarks/`: load bot, scenario scripts, raw results.

## Benchmark results

Host: i5-6500, 4 cores, 15 GiB RAM, JDK 25. Bots and server on the same host. Single runs; variance not measured. Raw data in [benchmarks/results](benchmarks/results).

| Scenario | Build | Region MSPT mean | p95 | p99 | Note |
|---|---|---|---|---|---|
| 1500 cows, 1 region | Canvas baseline (Phase 1) | 16.94 | not measured | not measured | |
| 50 players, 1 region | Canvas baseline (Phase 1) | 12.14 | not measured | not measured | |
| 50 players, 1 region | before waypoint patch | 24.22 | 35.56 | 40.45 | |
| 50 players, 1 region | after waypoint patch | 22.52 | 33.00 | 37.15 | same waypoint update packets; one allocation site removed |
| 1500 cows, 1 region | Phase 4 build | 12.94 | 23.70 | 27.44 | |
| 1500 cows, 1 region | waypoint build | 15.88 | 26.44 | 30.88 | entity path unchanged vs row above: shows run-to-run noise |
| 1500 cows, 1 region | collision patch (reverted) | 16.41 | 28.11 | 31.44 | no gain over noise |
| 2 regions, 1 vs 2 tick threads | Phase 4 | see [report](docs/reports/phase-4.md) | | | no consistent gain |

Run-to-run noise on this host is about 20% of MSPT, so no MSPT speedup is claimed. Details: [docs/reports](docs/reports).

## Reporting problems

Open an issue on this repository. Do not report FoliageMC problems to Canvas, Folia, or Paper.
