# Phase 7 report: tick budget

## Done
- `tick-budget.yml`: `budget.mode` (`off` default, `observe`), `budget.budget-ms` (default 50, 1–1000). Both reload hot.
- Observe mode counts region ticks longer than the budget; `/foliagemc regions` shows `over budget N` per region.
- No system is deferred in any mode.

## Tests
- `MetricsTest.estimatorCountsOnlyTicksOverBudgetWhenBudgetSet`: off records nothing, boundary tick not counted, longer ticks counted.

## Not measured
- Overhead of observe mode: not measured (two config lookups and a compare per region tick).
- Deferral of random ticks or natural spawning: not built; no measured overload to justify it.
