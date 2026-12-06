# Canvas architecture (as read, base 846f94a9)

Base: `origin/main` = `upstream/main` = `846f94a9750cef457157d28aaaa2b7c5ba7596a9`, `mcVersion = 26.3`, `apiVersion = 26.3`, `paperRef = d03ab77e914d61aa060b81646b40ac4221391ba9` (`gradle.properties`). Paths below are relative to the repo after `./gradlew applyAllPatches`; `canvas-server/src/minecraft/java` is generated from `canvas-server/minecraft-patches`, `paper-server/` from Paper at `paperRef` plus Folia/Canvas Paper patches.

## Build and patch layout

- Gradle 9.8.0, plugin `io.canvasmc.weaver.patcher` / `weaver-core` 2.5.2 (Canvas's paperweight fork, printed at configure time).
- Toolchain Java 25 (`build.gradle.kts`: `JavaLanguageVersion.of(25)`, `options.release = 25`).
- Patch sets: `canvas-server/minecraft-patches/base` (0001 Rebrand … 0007 Batch Connection Packet Writes), `features` (0001–0005), `sources` (whole-file patches), and `canvas-server/paper-patches`, `canvas-api/paper-patches`.
- Plain source sets (not patches): `canvas-server/src/main/java/io/canvasmc/canvas/**` (`GlobalConfiguration`, `WorldConfig`, configuration framework, subcommands, spark integration). New FoliageMC classes can live here as plain files under `io.foliagemc`, which keeps them out of patch churn.
- Commands: `./gradlew applyAllPatches`, `./gradlew createPaperclipJar` → `canvas-server/build/libs/canvas-paperclip-26.3.local-SNAPSHOT.jar`, `./gradlew rebuildAllServerPatches rebuildPaperApiPatches rebuildPaperSingleFilePatches` (from `.github/workflows/test-pr.yml`), `./gradlew runDevServer`. Helper scripts `rbp.sh` (rebuild patches), `scripts/apatch.sh`, `pre_update.sh`.
- Clean upstream build: compiles, boots (`Done (9.9–15.8s)`), accepts players (5 and 50 raw-protocol bots reached play state and moved), stops cleanly (`RegionShutdownThread` halts scheduler, chunk systems, process exits).

## Canvas vs Folia vs Paper deltas

- Paper: single main thread; Moonrise chunk system (`ca.spottedleaf.moonrise.*`), collision rewrite (`CollisionUtil`).
- Folia: region threading (`io.papermc.paper.threadedregions.*`), `TickThread` ownership checks, Bukkit scheduler disabled: `CraftScheduler.handle` throws `UnsupportedOperationException("Unsupported in region threading")` (`paper-server/.../craftbukkit/scheduler/CraftScheduler.java:517`), so every `BukkitScheduler.runTask*` call fails.
- Canvas: pluggable region scheduler (`io.canvasmc.canvas.threadedregions.SchedulerRegistry`, entries `AFFINITY` (default, `DEFAULT_SCHEDULER`), `EDF`, `WORK_STEALING`), `AffinitySchedulerThreadPool`, `CanvasRegionizedWorldData`, `ServerRegionTickManager`, region profiler (`profiler/RegionProfiler`), `RegionizedWaypointManager`, `BalancedChunkSystem` executor, batched connection packet writes (base patch 0007), per-world entity collision mode (`WorldConfig.Entities.EntityCollisionMode`, used in `LivingEntity.pushEntities`).

## Regions

- `ThreadedRegionizer` (`canvas-server/src/minecraft/java/io/papermc/paper/threadedregions/ThreadedRegionizer.java`): world split into sections of `2^gridExponent` chunks; `addChunk`/`removeChunk` create, merge and split regions under a write lock (`acquireReadLock`/`releaseReadLock` for readers). Region states `STATE_TRANSIENT`, `STATE_READY`, `STATE_TICKING`, `STATE_DEAD` (`ThreadedRegion`, lines 769–772); `tryMarkTicking`/`markNotTicking` gate ticking. Merge/split callbacks: `TickRegions.preMerge`, `preSplit`, `onRegionCreate/Destroy/Active/Inactive`.
- Region data: `TickRegions.TickRegionData` holds `RegionizedWorldData` via `CanvasRegionizedWorldData`, a `ConcreteRegionTickHandle`, save tickets.

## Region tick loop and thread sizing

- `TickRegions.getTickThreads`: when `threaded-regions.threads <= 0`, `cores/2`, then `1` if that is `<= 4`, else `/4`. On this 4-core host the default is **1 tick thread** (log: `Initialized AFFINITY scheduler entry with 1 target thread(s)`).
- `TickRegionScheduler.RegionScheduleHandle.runTick` / `runTasks` run each region's tick and its task queue on a `TickThreadRunner` (extends `TickThread`). `setTickingRegion` stores the current region in the runner thread; `getCurrentRegion()` reads it.
- Global tick: `RegionizedServer.GlobalTickTickHandle` (global region: weather, time, global saved data).
- Watchdog: `FoliaWatchdogThread` with `RunningTick` per tick.

## Schedulers (plugin-facing)

- `FoliaRegionScheduler`, `FoliaGlobalRegionScheduler`, `FoliaAsyncScheduler`, `FoliaEntityScheduler` (`paper-server/.../threadedregions/scheduler/`).
- Entity scheduler: `io.papermc.paper.threadedregions.EntityScheduler` uses `synchronized (this.stateLock)` and an `ArrayDeque` (lines 52–242); `schedule(run, retired, delay)` supports a retired callback when the entity is removed. `scheduleOrExecute` runs inline if already on the owning thread.

## Chunks

- Moonrise chunk system (`ca.spottedleaf.moonrise.patches.chunk_system.*`), `ChunkHolderManager` halts per world on shutdown. Canvas replaces the worker executor (base patch 0006 `Replace-Moonrise-Executor`, `io.canvasmc.canvas.world.chunk_system.ChunkSystemExecutor`, `BalancedChunkSystem`). Default worker count from `MoonriseCommon`: `getTotalCores() / 2`.
- Chunk tick: `ServerChunkCache.tickChunks` (random ticks, spawning).

## Entity, block entity, world ticking

- `ServerLevel.tick` → `tickNonPassenger` per entity; `Level.tickBlockEntities` for block entities. Per-region entity lists live in `RegionizedWorldData`.

## Movement and collisions

- `Entity.move(MoverType, Vec3)` (`Entity.java:1230`) → `Entity.collide` (`Entity.java:1741`), already rewritten by Paper/Moonrise: zero-movement early exit, `CollisionUtil.getEntityHardCollisions`, `getCollisionsForBlocksOrWorldBorder`, `performCollisions`; step-height retry when horizontally blocked.
- `LivingEntity.pushEntities` (`LivingEntity.java:3934`): Canvas collision mode check, Paper early exits (not pushable, team NEVER, cramming 0), then `Level.getPushableEntities` → entity-in-box query.
- `Entity.checkInsideBlocks` and `EntityFluidInteraction.update` run each tick per entity.
- Player movement: `ServerGamePacketListenerImpl.handleMovePlayer` (`:1594`) validates (`containsInvalidValues`, one position per client tick via `receivedPositionThisTick`, reset in `handleClientTickEnd` at `:4009–4017`), then `handlePlayerPositionChange` → `Entity.move`. Teleport accept is rejected outside the owning region (`handleAcceptTeleportPacket`, Folia block at `:868`).

## Tracking and network

- `ChunkMap.tick` → `TrackedEntity.updatePlayer`, `ServerEntity.sendChanges`.
- Network writes batched per connection (base patch 0007); netty threads do encoding/compression; `Connection.send` enqueues `PacketSendAction` objects.

## Events and thread checks

- `PaperEventManager.callEvent` rejects sync events off a tick thread and async events on one (`PaperEventManager.java:43–45`).
- `TickThread.ensureTickThread(...)` overloads for world+pos/chunk/entity/AABB (`paper-server/.../moonrise/common/util/TickThread.java:141–204`); `isTickThreadFor` checks region ownership. 105 generated server files call `ensureTickThread`/`isTickThreadFor`.

## Existing profiling hooks

- Bundled spark (`io.canvasmc.canvas.spark.FoliaSparkPlugin`, `FoliaPlatformInfo`).
- Canvas region profiler (`profiler/RegionProfiler`), disabled when the scheduler lacks support (log: `Region profiling is disabled`).
- `/tps` health report (per-region util, MSPT, TPS, chunk/player/entity counts).

## unverified

- unverified: how `WORK_STEALING` and `EDF` differ in fairness under heavy/light region mixes; not read in depth.
- unverified: exact netty pipeline stage where compression runs for batched writes.
