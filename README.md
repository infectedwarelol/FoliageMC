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

## Reporting problems

Open an issue on this repository. Do not report FoliageMC problems to Canvas, Folia, or Paper.
