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

Host: Ryzen 9 9950X (32 threads), 186 GB RAM, Docker under Calagopus. Server container: 40 GB limit, 36 GB heap, 12 region threads, Java 25, view and simulation distance 10, world pre-generated to a 3000-block radius, plugins TAB, ViaVersion and Chunky. Load comes from raw-protocol bots plus RCON actions: chat, commands, teleports, block place/break, inventory, kills and respawns, zombie fights, mob spawning, PvP damage and plugin commands. Each scenario ran once and variance was not measured. Each sample covers 120 s of measurement after the bots finish joining (105 s for r5 #28). Raw data: [benchmarks/results/campaign](benchmarks/results/campaign). Full method and history: [docs/reports/benchmark-campaign.md](docs/reports/benchmark-campaign.md).

### Final comparison (clean harness, 7 Dec 2026)

"Worst region MSPT" means the slowest region in each `/tps` sample.

| # | Workload | Bots | Build | Worst region MSPT mean | peak | Min TPS | Bots online at end |
|---|---|---|---|---|---|---|---|
| 2 | walk | 50 | FoliageMC r4 | 5.3 | 5.7 | 20.0 | 50 |
| 21 | mixed SMP | 300 | FoliageMC r4 | 34.4 | 40.4 | 19.93 | 300 |
| 28 | extreme mixed | 600 | FoliageMC r3 | 140.6 | 189.7 | 5.24 | 600 |
| 28 | extreme mixed | 600 | FoliageMC r4 | 131.3 | 140.5 | 7.10 | 600 |
| 28 | extreme mixed | 600 | FoliageMC r5 | 138.0 | 167.2 | 5.84 | 599 |
| 29 | extreme mixed (largest) | 800 | stock Canvas | 22,274.9 | 28,935.5 | 0.03 | 573 |
| 29 | extreme mixed (largest) | 800 | FoliageMC r4 | 270.0 | 362.6 | 2.76 | 652 |
| 29 | extreme mixed (largest) | 800 | FoliageMC r5 | 306.4 | 318.2 | 3.12 | 739 |

Measured on the largest benchmark (#29): stock Canvas 22,275 MSPT mean against FoliageMC 270-306 MSPT, about 73-82x less tick time. Most of the gain comes from the locator-bar throttle: stock Canvas sends waypoint updates for every pair of players every tick.

**The 65 MSPT maximum and 17 TPS minimum targets were not met on the largest benchmark.** The best peak was 318 MSPT and the best minimum TPS was 3.1. At 300 bots (#21) the server held 20 TPS with a 40 MSPT peak.

Between FoliageMC builds on #28, the r3 -> r4 -> r5 differences (131-141 MSPT mean) are within single-run noise. No speedup is claimed from the r4/r5 patches.

### Why the largest benchmark misses the target

- Most of the 600-800 bots never leave spawn during the run: about 240 teleports are issued per run, and kills send bots back to spawn. About 450-750 players end up in one Folia region, and a region ticks on one thread.
- Hot spots on that thread (JFR, r4 #28): entity tracker `ChunkMap$TrackedEntity.updatePlayer` 13% (vanilla visibility work, O(players²) when everyone is in view), locator bar 12% (O(players²) by design, already throttled), entity-scheduler cross-region queues 8.5%, natural spawning 7%.
- Getting under 65 MSPT here would mean spreading players over more regions or changing vanilla visibility and locator-bar semantics. Neither was done.

### Optimizations in FoliageMC

| Patch | What it does | Measured effect |
|---|---|---|
| 0007/0008 locator bar | allocation cleanup; configurable update throttle (`locator-bar.update-interval-ticks`, 5 on SMP) | removes the stock Canvas collapse (22 s/tick at 800 players) |
| 0009 targeting prefilter | skips out-of-range entities in nearest-target search | same results; 1M-case test |
| 0010 spawning lookup | nearest-player check uses region `NearbyPlayers` first | top hot spot removed from the spawn path |
| 0011 waypoint dispatch | same-thread waypoint updates skip the entity-scheduler lock; squared distance | within noise on #28 and #29 |

### Phase 2: locator bar and region distribution (7 Dec 2026, 90 min)

Scenario 29 below is the same 800-bot extreme mixed load. Scenario 31 is identical, except that every bot is first teleported to one of 16 clusters 2000 blocks from spawn, testing distributed players. All runs use grid-exponent 4 unless noted; samples cover 120 s.

| Run | Build | Scenario | Bots logged in | Worst region MSPT mean | peak | Min TPS | Regions |
|---|---|---|---|---|---|---|---|
| r5 | r5 | 29 concentrated | 739 | 306.4 | 318.2 | 3.12 | 3 |
| r5b | r5 | 29 concentrated | 688 | 305.0 | 468.6 | 2.04 | 1 |
| r6 | r6 | 29 concentrated | 624 | 200.0 | 242.3 | 3.90 | 1 |
| r6b | r6 | 29 concentrated | 607 | 245.7 | 560.3 | 1.82 | 3 |
| d5 | r5 | 31 distributed | 779 | 223.1 | 238.5 | 4.16 | 1 |
| d5g2 | r5, grid-exponent 2 | 31 distributed | 755 | 193.7 | 220.7 | 4.96 | 2 |
| r6 | r6 | 31 distributed | 627 | 120.0 | 143.5 | 6.95 | 1 |

Container CPU averaged 4.3-5.3 cores and RSS stayed at 37.2 GB (pre-touched 36 GB heap). GC: 83-88 collections per run, max pause 103-215 ms.

**Result:** the 65 MSPT / 17 TPS target was not met. Between 112 and 193 of the 800 bots time out during login on every run, on both builds, so the player count differs from run to run. Because of that, **no r6 speedup is claimed.** Lower MSPT on r6 matches fewer players logged in, and the two r6 runs of #29 differ by 23%.

**Change in r6 (kept: tested, no regression seen):** the locator-bar throttle skips a waypoint broadcast or receiver refresh when the entity's block position has not changed since the last one, and forces one at least every 20 intervals. It only applies when `locator-bar.update-interval-ticks` > 1, and the default of 1 is unchanged. Tests: `WaypointThrottleTest`, 7 cases.

**Why bots land in one region:** the clusters are about 49 chunks apart. Folia merges regions whose loaded areas come within its minimum empty-section radius (8 chunks) plus view distance (10). Grid-exponent 2 produced only 2 regions. Killed bots respawn at spawn, which pulls players back together. Even with players spread out, the setup keeps one region, so region saturation, not generic server speed, is the limit.

**Investigated and rejected:**
- Connection packet-queue locking: flushing is already suspended for the whole region tick, so the `MultiThreadedQueue` cost is real packet volume.
- Hoisting tracker range out of the per-player loop: `getEffectiveRange` is already cheap without passengers.
- Incremental entity-tracker visibility: would change vanish/visibility semantics; not done.

**Remaining bottlenecks (JFR, r6 #29):** entity tracker `TrackedEntity.updatePlayer` 17% (O(players in view²)), packet queue draining about 10%, locator bar, natural spawning.

**Next highest-impact work:**
1. Find why logins time out at 800 bots (login/configuration path or the bot client), so runs are comparable.
2. Run several repetitions per build.
3. Batch entity-tracker visibility per chunk section.
4. Benchmark a workload whose clusters lie beyond Folia's merge distance.

### Capacity ramp (r6 build, mixed SMP workload, 7 Dec 2026)

Same workload as scenario 21 (bots spread over clusters, chat, commands, teleports, block/inventory/combat/death actions). One run per step, 120 s measured each. All bots logged in at every step.

| Bots | Worst region MSPT mean | peak | Min TPS | Regions |
|---|---|---|---|---|
| 325 | 35.5 | 40.1 | 20.00 | 7 |
| 350 | 51.1 | 54.5 | 18.30 | 2 |
| 375 | 53.8 | 57.2 | 17.44 | 2 |
| 400 | 87.7 | 92.3 | 10.81 | 1 |
| 450 | 110.2 | 116.0 | 8.63 | 1 |
| 500 | 123.5 | 132.4 | 7.50 | 2 |

About 325 players keep the busiest region at or under 40 MSPT and 20 TPS. Beyond that, the player regions merge into one or two, and TPS drops. Raw data: [capacity.jsonl](benchmarks/results/campaign/capacity.jsonl).

### Plugin SMP test (incomplete, 7 Dec 2026)

- **Plugins:** 65 Folia-flagged plugins from Modrinth were installed on the r6 build, and all 65 enabled. Initial failures were replaced:
  - Orebfuscator needs ProtocolLib -> replaced by AntiXray.
  - CoreProtect 24.1 does not support MC 26.3 -> replaced by Prism.
  - InteractiveChat failed to enable -> replaced by Insights.
  - DiscordSRV needs a bot token -> replaced by AxInventoryRestore.
  - Rejected as not Folia-compatible: EssentialsX, Multiverse-Core, InvSee++, FastAsyncWorldEdit, PlayerAuctions.
  - Left out on purpose: GrimAC (would kick bots), BlueMap (render load), Sonar and auth plugins (block bots).
- **Final plugin set:** AdvancedPortals, AdvancedServerList, ajLeaderboards, AntiXray, AxGraves, AxInventoryRestore, AxTrade, AxVaults, BackpackPlus, BreweryX, CarbonChat, Chunky, ChunkyBorder, ClickVillagers, CommandAPI, CrazyAuctions, CrazyCrates, CrazyEnchantments, DecentHolograms, ExecutableItems, FancyHolograms, FancyNpcs, FreedomChat, GSit, HeadDrop, HuskHomes, ImageFrame, Insights, ItemEdit, ItemTag, LibertyBans, LuckPerms, Maintenance, mclogs, MiniMOTD, MythicMobs, NBTAPI, nightcore, OnePlayerSleep, packetevents, PlaceholderAPI, PlugManX, Prism, PvPManager, QuickShop-Hikari, SCore, SimpleScore, SkinsRestorer, SmartSpawner, TAB, TheNewEconomy, Timber, TPA, UltimateTeams, VaultUnlocked, Veinminer, ViaBackwards, ViaRewind, ViaVersion, VillagerInABucket, Simple Voice Chat, Waypoints, WildRTP, WorldEdit, WorldGuard.
- **Workload:**
  - 350 bots, which send chat and run these commands themselves: `/rtp`, `/wild`, `/sethome`, `/home`, `/homes`, `/balance`, `/money`, `/vault`, `/sit`, `/ah`, `/bp`, `/pvp`, `/team list`, `/msg`, `/me`, `/list` and `/help`.
  - Through RCON: block place/break, inventory, zombie fights, mob spawns, PvP damage, kills and respawns, and TAB/Chunky commands.
  - Bots spread to 6 clusters at the start, plus cluster teleports every second and each bot leaving and rejoining about every 7 minutes.
  - Bot command execution was verified in the server log: all 17 commands were issued, about 400 per minute.
- **Run 1 (15 min, JFR on):** the server process exited (code 1) after about 6 min with container memory at 37.97 of 39.9 GB. That is consistent with too little native memory above the 36 GB heap, but not proven. No results were recorded.
- **UltimateTeams:** `/team list` throws `IncompatibleClassChangeError` (its shaded adventure library), so it was removed. Run 2 was stopped on request, and run 3 (5 min, 64 plugins) was also stopped on request before the driver wrote results.
- **Manual `/tps` readings during run 3** (not a full benchmark):

  | Time into the run | Players online | Regions | TPS | MSPT | Chunks loaded |
  |---|---|---|---|---|---|
  | ~4 min | 99 | 1 | 8.04 | 123.9 | 48,394 |
  | ~7 min | 99 | 1 | 7.39 | 134.8 | 36,607 |

  Over 8 minutes there were 160 keepalive kicks and 91 login timeouts. RTP/WildRTP spread bots over tens of thousands of chunks, which Folia kept in one region.
- **Not done:** the full 15-minute measurement, the five-bottleneck profile analysis, and a plugin-by-plugin overhead breakdown. No such results are claimed.

### Corrections, skipped tests and stability

- Results before 7 Dec 13:30 UTC (rounds r1-r3 in the report) are not comparable: bot player data persisted between scenarios, so bots rejoined scattered across the map. The harness now clears `bench-world/players` before each scenario.
- Skipped because of the deadlines: the full 30-scenario rerun on the clean harness, chunk-generation and exploration reruns, the stock Canvas runs below 800 bots, and the overnight soak.
- Earlier 60 min soaks (300 bots, JFR off, old harness) completed with flat memory and no MSPT drift. Some bot groups were kicked for keepalive timeout; the cause was not found. With JFR recording, the server process exited at about 24 min, twice.
- Test suite: 10,318 tests, 1 failure (`ShapelessRecipeMatchTest.predicate_plusRegular_renamedSatisfiesPredicateOnly`, recipe code that no FoliageMC patch touches; not checked against upstream). `inspect.sh`: 0 errors, 0 warnings.

## Reporting problems

Open an issue on this repository. Do not report FoliageMC problems to Canvas, Folia, or Paper.
