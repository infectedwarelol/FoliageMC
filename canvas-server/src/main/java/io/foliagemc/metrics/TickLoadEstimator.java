package io.foliagemc.metrics;

import io.foliagemc.config.FoliageConfig;

public final class TickLoadEstimator {
    private volatile double ewmaNanos;
    private volatile long lastTickNanos;
    private volatile long recordedTicks;

    public void record(final long tickNanos) {
        this.record(tickNanos, FoliageConfig.get(FoliageConfig.METRICS_EWMA_ALPHA));
    }

    public void record(final long tickNanos, final double alpha) {
        if (tickNanos < 0L) {
            return;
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

    public long recordedTicks() {
        return this.recordedTicks;
    }
}
