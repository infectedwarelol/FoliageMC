# SMP benchmark campaign (December 2026)

## Setup

- Host: Ryzen 9 9950X (16 cores / 32 threads), 186 GB RAM, Docker under the Calagopus panel (Wings).
- Server: SMP container, 40 GB memory limit, heap 36 GB (panel startup: 90% of limit, Aikar flags, AlwaysPreTouch, CompactObjectHeaders), Java 25.
- World: bench-world, pre-generated with Chunky to a 3000-block radius. view-distance 10, simulation-distance 10.
- Folia: threaded-regions.threads 12. FoliageMC networking.yml locator-bar.update-interval-ticks 5.
- Plugins: TAB 6.2.1, ViaVersion 5.12.3, Chunky 1.5.66.
- Load: raw-protocol bots (benchmarks/bot/bot.js) in a node container sharing the SMP network namespace. Actions through RCON (benchmarks/scripts/campaign-driver.js). Scenario list: benchmarks/campaign/scenarios.json. Runner: benchmarks/campaign/run-campaign.sh.
- Per scenario: fresh server restart, bot ramp at 5 joins/s, then measurement; /tps every 15 s, docker stats every 5 s, JFR profile, watchdog count.
- Metric "worst region MSPT": highest MSPT among all regions in a /tps sample (5 s window). max = worst sample; mean = mean of samples.
- Each scenario ran once. Run-to-run variance was not measured, so differences under ~20% are not claimed as wins.

## Round 1 (baseline build: phases 1-10)

| # | Scenario | Bots | Worst region MSPT max | mean | Min TPS | Bots online at end | GC max pause ms | Container CPU mean % | Watchdog |
|---|---|---|---|---|---|---|---|---|---|
| 1 | idle baseline | 0 | - | - | 20 | - | 0 | 3 | 0 |
| 2 | walk 50 | 50 | 29.1 | 27.0 | 19.9 | 50 | 271.5 | 360 | 0 |
| 3 | walk 100 | 100 | 88.2 | 83.0 | 11.4 | 100 | 246.2 | 675 | 0 |
| 4 | join/leave churn 100 | 100 | 95.2 | 92.1 | 10.5 | 97 | 233.3 | 655 | 0 |
| 5 | chat + commands 100 | 100 | 77 | 75.3 | 13.0 | 100 | 236.5 | 579 | 0 |
| 6 | clustered teleports 100 | 100 | 85.7 | 52.6 | 11.6 | 100 | 240.4 | 378 | 0 |
| 7 | spread teleports 100 | 100 | 327.7 | 243.4 | 3 | 100 | 168.5 | 215 | 0 |
| 8 | place/break blocks 100 | 100 | 251.4 | 229.8 | 4.0 | 100 | 243.4 | 183 | 0 |
| 9 | inventory 100 | 100 | 211.0 | 201.8 | 4.7 | 100 | 239.9 | 190 | 0 |
| 10 | death/respawn 100 | 100 | 183.9 | 95.0 | 5.4 | 100 | 232.3 | 198 | 0 |
| 11 | fight zombies 100 | 100 | 47.3 | 35.2 | 19.9 | 100 | 83.2 | 269 | 0 |
| 12 | spawn entities 100 | 100 | 63.6 | 40.1 | 15.7 | 100 | 67.3 | 276 | 0 |
| 13 | pvp 100 | 100 | 20.7 | 20.0 | 20 | 100 | 61.0 | 126 | 0 |
| 14 | plugin + vanilla commands 100 | 100 | 16.6 | 16.0 | 20 | 100 | 51.5 | 103 | 0 |
| 15 | explore new terrain 50 | 50 | 47.0 | 29.1 | 17.9 | 50 | 164.6 | 643 | 0 |
| 16 | 1500 endermen + 100 players | 100 | 47.8 | 36.6 | 17.8 | 100 | 225.0 | 569 | 0 |
| 17 | mixed SMP 100 | 100 | 26.2 | 19.6 | 19.8 | 100 | 246.9 | 313 | 0 |
| 18 | mixed SMP 150 | 150 | 67.0 | 50.6 | 14.9 | 150 | 196.8 | 270 | 0 |
| 19 | mixed SMP 200 | 200 | 82.0 | 73.3 | 12.1 | 200 | 203.3 | 369 | 0 |
| 20 | mixed SMP 250 | 250 | 155.6 | 125.2 | 6.4 | 250 | 204.4 | 460 | 0 |
| 21 | mixed SMP 300 | 300 | 194.2 | 145.1 | 4.5 | 300 | 190.8 | 439 | 0 |
| 22 | mixed SMP 400 | 400 | 440.8 | 389.0 | 2.2 | 400 | 204.9 | 838 | 0 |
| 23 | mixed SMP 500 | 500 | 939.5 | 661.4 | 1.0 | 500 | 192.5 | 986 | 0 |
| 24 | churn + mixed 300 | 300 | 225.0 | 200.6 | 4.4 | 292 | 181.0 | 315 | 0 |
| 25 | explore + mixed 200 | 200 | 802.4 | 447.5 | 1.2 | 200 | 177.0 | 759 | 0 |
| 26 | spread teleports 300 | 300 | 1129.1 | 937.1 | 0.9 | 300 | 230.8 | 526 | 0 |
| 27 | spread teleports 500 (worst case) | 500 | 1550.9 | 1505.3 | 0.6 | 500 | 268.7 | 653 | 0 |
| 28 | extreme mixed 600 | 600 | 1570.9 | 1328.6 | 0.6 | 600 | 239.7 | 562 | 0 |
| 29 | extreme mixed 800 | 800 | 1329.2 | 1226.9 | 0.7 | 800 | 224.4 | 565 | 0 |
| 30 | soak: mixed 300 for 60 min | 300 | 349.9 | 91.8 | 2.8 | 0 | 0 | 405 | 0 |

## Bottlenecks and root causes

1. Natural spawning nearest-player scan (dominant from 100 players up). For every spawn attempt, Canvas's canvas$nearestPlayerDistanceSqr walked every player in the region. With merged regions holding 100-600 players, this was 10-16% of region thread time (JFR self time); NaturalSpawner was 13-23% inclusive.
2. Random ticks and chunk ticking (PalettedContainer.get, isRandomlyTickingBlocks) scale with loaded chunk count. That is vanilla work and was left alone.
3. Spread teleports (scenarios 7, 26, 27) and exploration put players in many distant spots whose loaded areas touch, so Folia merges them into one giant region that runs on one thread. This is a Folia design limit, not a code defect.
4. Lower ticks/s under heavy load came from region thread time, not GC. Max GC pause stayed at 50-270 ms and there were 0 watchdog reports in all 30 scenarios.

## Fix: FoliageMC-Spawning-NearbyPlayerLookup (patch 0010)

Approaches considered:
- A (chosen): first scan the region's NearbyPlayers SPAWN_RANGE list for the spawn position's chunk (players within 8 chunks). Any player within 128 blocks horizontally is always in that list, so a nearest distance <= 128 blocks is exact. The full region scan runs only when nothing is that close. Callers only compare the distance against 24 blocks and the 128-block despawn distance, so spawn results are unchanged.
- B (rejected): cache the nearest distance per chunk per tick. Spawn positions vary within the chunk, so the cached value would be wrong near the 24-block and 128-block thresholds and spawn behaviour would change.
- C (added on top of A): check isSpectator() only for a player that would become the new nearest. getGameModeForPlayer had been 2.6-4.1% of self time.

Folia safety: NearbyPlayers is region-local (RegionizedWorldData) and is read on the owning region thread, as Moonrise already does for spawn-range checks.

## Before / after (same scenarios, same host)

| # | Scenario | r1 worst MSPT max / mean | r2 (A) max / mean | r3 (A+C) max / mean | Min TPS r1 -> latest |
|---|---|---|---|---|---|
| 3 | walk 100 | 88.2 / 83.0 | 42.0 / 34 | - | 11.4 -> 19.8 |
| 7 | spread teleports 100 | 327.7 / 243.4 | 210.8 / 165 | - | 3.0 -> 4.68 |
| 21 | mixed SMP 300 | 194.2 / 145.1 | 266.3 / 207 | 84.9 / 80 | 4.51 -> 11.75 |
| 23 | mixed SMP 500 | 939.5 / 661.4 | 424.7 / 392 | - | 1.01 -> 2.35 |
| 26 | spread teleports 300 | 1129.1 / 937.1 | 590.6 / 451 | - | 0.86 -> 1.66 |
| 28 | extreme mixed 600 | 1570.9 / 1328.6 | 1084.9 / 966 | 445.0 / 417 | 0.63 -> 2.24 |

Scenario 21 got worse in r2 and better in r3. With single runs, part of every delta here may be noise.

## Soak (scenario 30: mixed 300 for 60 min)

| Run | Profiler | Outcome | Worst MSPT p50 / p95 / max | Min TPS | Bots online at end |
|---|---|---|---|---|---|
| r1 | JFR on | server process exited (code 1) at ~24 min | - | - | - |
| r2 | JFR on | same exit at ~24 min | - | - | - |
| r2s (fix A) | JFR off | completed 60 min | 87.1 / 110.4 / 117.0 | 8.51 | 150 / 300 |
| r3s (fix A+C) | JFR off | completed 60 min | 52.9 / 83.1 / 112.4 | 8.88 | 225 / 300 |

- The ~24 min exit happened only with a 60 min JFR profile recording, twice, with no OOM kill, no hs_err file and no watchdog report. Without JFR the soak finished both times. Treat it as a profiling artefact.
- MSPT showed no upward trend over the hour. RSS stayed at 36.1-36.2 GB (pre-touched heap) and disk stayed flat, so no leak was seen.
- Open issue: in the soaks, groups of ~75 bots were kicked for keepalive timeout at the same instant (2 bursts in r2s, 1 in r3s). All bot ids were ≡ 1 mod 4. The server kept ticking and logged no watchdog report. Root cause not found yet; could be a stalled region or the bot client.

## Limitations

- Single run per scenario; no confidence intervals.
- Server and bots share the host; the bots use CPU too.
- No stock Canvas comparison in this campaign; the before numbers are FoliageMC phases 1-10.
- Spread-out player counts above ~300 remain region-bound, a Folia limit.

Raw data: benchmarks/results/campaign/.

## Correction and final runs (7 Dec 2026)

- Harness flaw: in 26.x, player data lives in `bench-world/players/`, so earlier cleanup never removed bot positions. Rounds r1-r3 above ran with bots scattered from previous scenarios, which merged them into one 33k-43k chunk region. Fixed in run-campaign.sh.
- Grid exponent 2 and 3 were tried (approach to split regions). There was no change while the flaw was present, and it was not retested afterwards. The default of 4 is kept.
- Final clean results and the comparison against stock Canvas are in README.md and benchmarks/results/campaign/final.jsonl.
