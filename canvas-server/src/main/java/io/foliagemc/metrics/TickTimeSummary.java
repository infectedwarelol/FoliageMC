package io.foliagemc.metrics;

import java.util.Arrays;

public record TickTimeSummary(int samples, double meanMillis, double p50Millis, double p95Millis, double p99Millis, double maxMillis) {
    public static final TickTimeSummary EMPTY = new TickTimeSummary(0, 0.0, 0.0, 0.0, 0.0, 0.0);

    private static final double NANOS_PER_MILLI = 1_000_000.0;

    public static TickTimeSummary of(final long[] tickNanos) {
        if (tickNanos.length == 0) {
            return EMPTY;
        }
        final long[] sorted = tickNanos.clone();
        Arrays.sort(sorted);
        double sum = 0.0;
        for (final long value : sorted) {
            sum += value;
        }
        return new TickTimeSummary(
            sorted.length,
            sum / sorted.length / NANOS_PER_MILLI,
            percentile(sorted, 0.50) / NANOS_PER_MILLI,
            percentile(sorted, 0.95) / NANOS_PER_MILLI,
            percentile(sorted, 0.99) / NANOS_PER_MILLI,
            sorted[sorted.length - 1] / NANOS_PER_MILLI
        );
    }

    static double percentile(final long[] sorted, final double fraction) {
        if (sorted.length == 0) {
            throw new IllegalArgumentException("No samples");
        }
        if (!(fraction > 0.0 && fraction <= 1.0)) {
            throw new IllegalArgumentException("Fraction must be in (0, 1], got " + fraction);
        }
        final int rank = (int) Math.ceil(fraction * sorted.length);
        return sorted[Math.clamp(rank - 1, 0, sorted.length - 1)];
    }
}
