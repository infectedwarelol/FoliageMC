# Baseline profile: stock Canvas 846f94a9

Raw data: `benchmarks/results/2026-12-06-846f94a9-phase1/`.

## Environment

- CPU: Intel Core i5-6500 @ 3.20 GHz, 4 cores, no SMT. RAM 15 GiB. Linux 7.3.6-arch1-2.
- JVM: OpenJDK 25 (`/usr/lib/jvm/java-25-openjdk`), `-Xms4G -Xmx4G -XX:+UseG1GC`, JFR `settings=profile`.
- Canvas default: 1 region tick thread on this host (`TickRegions.getTickThreads`).
- Bots run on the same host (Node 26.13.1), so player-load numbers include client CPU contention.
- Harness: `benchmarks/scripts/run-scenario.sh`, analysis `benchmarks/scripts/jfr_summary.py`. 60 s measurement window after a 20 s warmup. Percentages are share of JFR CPU samples on `Folia Region Scheduler Thread #*` threads inside the window. Allocation rates come from JFR `ObjectAllocationSample` weights (statistical estimate, not exact bytes).

## Load A: 1500 cows, one region (entity-heavy)

`/tps`: 1 region, 81 chunks, 1501 entities, **16.94 MSPT**, 20.00 TPS, 33.9% util. Single run, no variance measured.

Inclusive share of region-thread CPU (2439 samples):

| Path | % |
|---|---|
| entity tick (`tickNonPassenger`) | 89.5 |
| `LivingEntity.pushEntities` | 23.6 |
| `Level.getEntities` (entity-in-box) | 22.2 |
| `Entity.checkInsideBlocks` | 17.4 |
| `EntityFluidInteraction.update` | 11.7 |
| `Entity.move` | 9.5 |
| `Entity.collide` | 5.1 |
| `GoalSelector.tick` | 4.9 |
| block collisions (`CollisionUtil.getCollisionsForBlocksOrWorldBorder`) | 3.4 |
| tracking (`ChunkMap.tick`) | 2.1 |
| entity hard collisions | 1.4 |

Top self time: `AABB.intersects` 13.9%, `ChunkEntitySlices$EntityCollectionBySection.getEntities` 5.6%, `ImmutableCollections$ListItr.next` 4.0%, `PalettedContainer.get` 1.9%, `Entity.getBoundingBox` 1.7%.

Allocation (region threads): ~100 MiB/s sampled. Top sites: `Vec3.add` 13.2%, `AABB.inflate` 9.5%, `BlockGetter.forEachBlockIntersectedBetween` 9.4%, `EntityDimensions.makeBoundingBox` 6.8%, `Fluid.getAABB` 6.6%, `Entity.checkInsideBlocks` 4.3%, `AABB.getCenter` 4.3%.

## Load B: 50 players, one region (Scenario A shape)

50 bots, all joined, 0 kicks, ~93.7k movement packets in ~90 s. `/tps`: 324 chunks, 50 players, 348 entities, **12.14 MSPT**, 20.00 TPS, 16.4% util.

Inclusive share of region-thread CPU (1490 samples):

| Path | % |
|---|---|
| region task queue (`runTasks`, where packets are handled) | 32.6 |
| `ServerGamePacketListenerImpl.handleMovePlayer` | 30.8 |
| `EntityScheduler.scheduleOrExecute` | 23.0 |
| entity tick | 23.1 |
| `Entity.move` | 20.9 |
| chunk tick | 10.2 |
| `ServerPlayer.doTick` | 9.2 |
| `RegionizedWaypointManager.updatePlayer` | 8.9 |
| tracking (`ChunkMap.tick`) | 8.1 |
| `TrackedEntity.updatePlayer` | 4.5 |
| `checkInsideBlocks` | 3.7 |
| `Entity.collide` | 3.0 |
| `pushEntities` | 1.0 |

Top self time: `EntityScheduler.scheduleOrExecute` 2.7%, `RegionizedWaypointManager.updateWaypoint` 2.6%, `TickThread.isTickThreadFor` 2.2%, waypoint lambda 2.1%, `Object2ObjectOpenHashMap.get` 2.1%.

Allocation (region threads): ~43.5 MiB/s sampled. Top sites: `RegionizedWaypointManager.lambda$updatePlayer$0` 13.2%, `RegionizedWaypointManager.updateWaypoint` 9.5%, `Connection$PacketSendAction.<init>` 4.6%, `EntityCollectionBySection.getEntities` 4.4%, `Connection.send` 4.4%, `MultiThreadedQueue.offer` 4.3%.

GC: G1 young pauses during the run 15–57 ms (see `*-gc.log`), heap after GC ~425 MiB.

## Collisions and movement, separated

- Entity-heavy: collisions proper (`collide` 5.1%) are small; the cost is broad-phase entity queries from `pushEntities` (23.6%) and per-tick block/fluid scans (`checkInsideBlocks` 17.4% + fluid 11.7%) that allocate `AABB`/`Vec3`/`BlockPos` objects.
- Player-heavy: `handleMovePlayer` (30.8%) dominates; within it, `Entity.move` and the waypoint manager (locator bar), plus `EntityScheduler.scheduleOrExecute` overhead from per-player callbacks.

## Conclusions for later phases

1. Scenario A is bound by per-move work on one thread: waypoint updates per movement and entity-scheduler hops are the cheapest targets that do not change gameplay.
2. Entity-heavy load is bound by `pushEntities` broad phase and `checkInsideBlocks`/fluid allocations.
3. Block entities (0.04–0.4%) do not show up in these loads; chunk lanes for block entities have no measured cost to win back here.

## not measured

- not measured: 100/150 players (host has 4 cores and shares them with the bots; planned in Phase 9 with results marked accordingly).
- not measured: run-to-run variance (single run per load).
