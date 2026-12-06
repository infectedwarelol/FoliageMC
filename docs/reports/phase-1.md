# Phase 1 report: research

## What changed

- No production code. Added `docs/01-canvas-architecture.md`, `docs/02-ownership-matrix.md`, `docs/03-baseline-profile.md`, `docs/decisions.md`.
- Benchmark harness seed: `benchmarks/bot/bot.js` (raw-protocol bot, no dependencies), `benchmarks/scripts/run-scenario.sh`, `benchmarks/scripts/jfr_summary.py`, raw results in `benchmarks/results/2026-12-06-846f94a9-phase1/`.
- Added remote `upstream` (CraftCanvasMC/Canvas, fetch only).

## Inspection, audit, build

- inspect: unavailable (no `inspect.sh` in repo yet; created in Phase 3).
- Build: `applyAllPatches` and `createPaperclipJar` pass with Java 25 (with the local-only Maven workaround in `docs/decisions.md`).
- Boot: world loads, 50 players connect and move, `stop` exits cleanly.

## Tests

- No new Java tests (no production code).
- Bot smoke test: 5 bots, 15 s, 0 kicks; 50 bots, 90 s, 0 kicks.

## Measurements

See `docs/03-baseline-profile.md`: 1500 cows 16.94 MSPT; 50 players 12.14 MSPT (single runs).

## Risks and open questions

- Canvas Maven outage blocks clean builds without the workaround; CI will fail until it recovers.
- Default tick-thread sizing gives 1 thread on 4-core hosts, so region parallelism is absent here.

## unverified

- Listed at the end of `docs/01-canvas-architecture.md` and `docs/02-ownership-matrix.md`.

## Decisions

See `docs/decisions.md` entries tagged P1.
