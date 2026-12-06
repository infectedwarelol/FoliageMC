# Phase 2 report: technical design

## What changed

- `docs/10-design.md`: thread model, lanes, tick budget, compatibility layer, movement/collision plan, config layout, test plan, self-review.

## Inspection, audit, build

- No code changes; build unchanged from Phase 1.

## Tests

- None (design only).

## Measurements

- not measured: design phase. Priorities ranked from `docs/03-baseline-profile.md`.

## Risks and open questions

- Lanes and tick budget have no measured benefit on Phase 1 loads; they are built as off-by-default infrastructure only if time allows after higher-ranked work.
- Routing sync Bukkit tasks to the global region does not make world access legal; plugins that touch the world from sync tasks still fail the existing thread checks.

## unverified

- Per-(caller, target) ordering of the Folia region scheduler across region merges.
- Waypoint manager change details and `checkInsideBlocks` early-exit feasibility.

## Decisions

- See `docs/decisions.md` (P2 entries).
