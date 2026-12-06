# Installing FoliageMC

## Requirements
- JDK 25 (64-bit).
- A host with 4+ cores. Region threading only helps when players are spread over separate regions.
- Plugins that declare `folia-supported: true`, or legacy plugins that only use `BukkitScheduler` (see [plugin-compatibility.md](plugin-compatibility.md)).

## Build
```bash
./gradlew applyAllPatches
./gradlew createPaperclipJar
```
Jar: `canvas-server/build/libs/foliagemc-paperclip-<version>.jar`. No prebuilt downloads exist.

## First start
```bash
java -Xms4G -Xmx4G -jar foliagemc-paperclip-26.3.local-SNAPSHOT.jar --nogui
```
Accept the EULA in `eula.txt`, then start again. FoliageMC writes its config to `config/foliagemc/`; Canvas, Folia, and Paper configs stay where they are on those servers.

## FoliageMC config files
| File | Keys today |
|---|---|
| `config.yml` | `metrics.window`, `metrics.ewma-alpha`, `metrics.region-list-limit` |
| `scheduler.yml` | `bukkit-scheduler.route-legacy-calls` (false), `bukkit-scheduler.max-pending-per-plugin` (10000) |
| `tick-budget.yml` | `budget.mode` (off), `budget.budget-ms` (50) |
| `diagnostics.yml` | `config.log-problems-on-load` (true) |
| `regions.yml`, `chunk-threading.yml`, `plugin-compatibility.yml`, `memory.yml`, `networking.yml` | none yet (version key only) |

Every key is described in its file header. Invalid values log a warning and fall back to the default; the file is not rewritten. `/foliagemc reload` applies all keys above.

## Commands
`/foliagemc <version|reload|status|regions|chunks|lanes|scheduler|threads|memory|profiler|diagnostics>`. Permission: `foliagemc.command.<subcommand>`.

## Updating
Replace the jar. Config files carry `config-version`; FoliageMC migrates older files and refuses to rewrite files from a newer version.
