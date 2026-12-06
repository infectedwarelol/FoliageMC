package io.foliagemc.metrics;

import io.foliagemc.config.FoliageConfig;

public final class TickLoadEstimator {
    private volatile double ewmaNanos;
    private volatile long lastTickNanos;
    private volatile long recordedTicks;
    private volatile long overBudgetTicks;

    public void record(final long tickNanos) {
        final long budgetNanos = "observe".equals(FoliageConfig.get(FoliageConfig.TICK_BUDGET_MODE))
            ? FoliageConfig.get(FoliageConfig.TICK_BUDGET_MS) * 1_000_000L
            : 0L;
        this.record(tickNanos, FoliageConfig.get(FoliageConfig.METRICS_EWMA_ALPHA), budgetNanos);
    }

    public void record(final long tickNanos, final double alpha) {
        this.record(tickNanos, alpha, 0L);
    }

    public void record(final long tickNanos, final double alpha, final long budgetNanos) {
        if (tickNanos < 0L) {
            return;
        }
        if (budgetNanos > 0L && tickNanos > budgetNanos) {
            this.overBudgetTicks = this.overBudgetTicks + 1L;
        }
        final long ticks = this.recordedTicks;
        final double current = this.ewmaNanos;
        this.ewmaNanos = ticks == 0L ? tickNanos : current + alpha * (tickNanos - current);
        this.lastTickNanos = tickNanos;
        this.recordedTicks = ticks + 1L;
    }

    public double ewmaMillis() {
        return this.ewmaNanos / 1_000_000.0;
    }

    public double lastTickMillis() {
        return this.lastTickNanos / 1_000_000.0;
    }

    public long overBudgetTicks() {
        return this.overBudgetTicks;
    }

    public long recordedTicks() {
        return this.recordedTicks;
    }
}
