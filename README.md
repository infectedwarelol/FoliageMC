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

Host: Ryzen 9 9950X (32 threads), 186 GB RAM, 40 GB container (36 GB heap), 12 region threads, Java 25, view and simulation distance 10, pre-generated world, TAB + ViaVersion + Chunky. 30 scenarios with raw-protocol bots, one run each, variance not measured. Full report: [docs/reports/benchmark-campaign.md](docs/reports/benchmark-campaign.md). Raw data: [benchmarks/results/campaign](benchmarks/results/campaign).

Main bottleneck found: natural spawning scanned every player in the region on each spawn attempt. Patch 0010 looks up nearby players first and gives the same spawn results.

| Scenario | Bots | Worst region MSPT max, before | after | Min TPS before -> after |
|---|---|---|---|---|
| walk | 100 | 88.2 | 42.0 | 11.4 -> 19.8 |
| spread teleports | 100 | 327.7 | 210.8 | 3.0 -> 4.68 |
| mixed SMP | 300 | 194.2 | 84.9 | 4.51 -> 11.75 |
| mixed SMP | 500 | 939.5 | 424.7 | 1.01 -> 2.35 |
| spread teleports | 300 | 1129.1 | 590.6 | 0.86 -> 1.66 |
| extreme mixed | 600 | 1570.9 | 445.0 | 0.63 -> 2.24 |

60 min soak, 300 bots, mixed load: worst region MSPT p50 52.9, p95 83.1; no MSPT drift, no memory growth, 0 watchdog reports. Open issue: groups of bots were kicked for keepalive timeout during the soaks (see report).

Players spread out so that their regions merge are limited by Folia's one-thread-per-region model (spread teleports 300 and 500 bots).

## Reporting problems

Open an issue on this repository. Do not report FoliageMC problems to Canvas, Folia, or Paper.
