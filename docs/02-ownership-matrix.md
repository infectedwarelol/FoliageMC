# Ownership matrix (Phase 1)

Classification: `parallel-safe`, `parallel-safe-with-conditions`, `region-thread-only`, `unknown`. "Writable set" means state that must belong only to the executing worker during a tick.

| Subsystem | Reads | Writes | Shared collections | Events fired | Cross-chunk access | Class |
|---|---|---|---|---|---|---|
| Mob AI (`GoalSelector.tick`, `Brain.tick`) | nearby entities (`Level.getEntities`), blocks, POI | own entity, targets of other entities (attack, breed), world (griefing, item pickup) | region entity lists, POI manager | `EntityTargetEvent`, `EntityChangeBlockEvent`, damage events | yes, sensor range up to follow range | region-thread-only |
| Entity tick (`ServerLevel.tickNonPassenger`) | world, neighbours | own entity, other entities (push, damage), world | region entity lists, entity section storage | many (move, damage, combust) | yes | region-thread-only |
| Pathfinding (`PathFinder.findPath`) | block states in a bounded box (`PathNavigationRegion` snapshot) | path object owned by navigation | none once region snapshot exists | none | bounded by follow range | parallel-safe-with-conditions: the input must be an immutable block snapshot; result applied on region thread |
| Collision (`Entity.collide`, `CollisionUtil`) | block shapes, other entity AABBs, world border | none (returns Vec3) | entity section lists read | none | expanded AABB of movement | parallel-safe-with-conditions only if no entity in range moves concurrently; otherwise region-thread-only |
| `pushEntities` | entities in AABB | velocity of other entities, cramming damage | entity section lists | damage events | AABB | region-thread-only |
| Tracking (`ChunkMap.tick`, `TrackedEntity.updatePlayer`) | entity positions, player view distance | seenBy sets, packets queued | tracker maps | `PlayerTrackEntityEvent` (Paper) | view distance | region-thread-only |
| Packet preparation (encode/compress) | immutable packet objects | byte buffers per connection | per-connection channel | none | none | parallel-safe-with-conditions: only after the packet object is immutable, ordering kept per connection; already on netty threads |
| Furnace family (`AbstractFurnaceBlockEntity.serverTick`) | own inventory, recipe manager (immutable at runtime), own block state | own inventory, own block state (`LIT`), `setChanged` | none when no hopper interaction | `FurnaceBurnEvent`, `FurnaceSmeltEvent`, `FurnaceStartSmeltEvent` | none (own position only) | parallel-safe-with-conditions: events must be dispatched on region thread, block-state update must be deferred to the region thread |
| Hopper (`HopperBlockEntity.pushItemsTick`) | neighbour containers, item entities above | neighbour inventories, item entities | entity lists | `InventoryMoveItemEvent`, `InventoryPickupItemEvent` | adjacent blocks | region-thread-only |
| Brewing stand | own inventory | own inventory, block state | none | `BrewEvent`, `BrewingStandFuelEvent` | none | parallel-safe-with-conditions (same as furnace) |
| Campfire | own items | own items, drops items into world | none | `BlockCookEvent` | none, but item drop writes world | region-thread-only for drops |
| Redstone / scheduled ticks | block states | block states, neighbour updates | level tick lists | `BlockRedstoneEvent`, physics | unbounded chains | region-thread-only |

## Why most is region-thread-only

Events are synchronous and plugins may read or write any owned state from a listener, so any system that fires a Bukkit event inside its tick needs the region thread at the point of dispatch (`PaperEventManager.callEvent` sync check). The furnace family is the most isolated candidate: its tick touches only its own inventory and block state, but it still fires three events. A lane implementation would have to compute progress off-thread and replay events plus the `LIT` state change on the region thread, which is a two-phase protocol, not a free win.

## unverified

- unverified: whether `RecipeManager` lookups allocate or touch mutable caches at runtime; must be read before any furnace lane.
- unverified: hopper interaction with furnaces at tick boundary ordering; furnace lanes must exclude furnaces adjacent to hoppers until proven.
