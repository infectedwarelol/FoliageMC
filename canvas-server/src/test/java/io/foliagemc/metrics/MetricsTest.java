package io.foliagemc.metrics;

import java.util.Random;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MetricsTest {
    private static final double EPSILON = 1.0E-9;

    @Test
    void summaryUsesNearestRankPercentiles() {
        final long[] ticks = new long[100];
        for (int index = 0; index < ticks.length; index++) {
            ticks[ticks.length - 1 - index] = (index + 1) * 1_000_000L;
        }
        final TickTimeSummary summary = TickTimeSummary.of(ticks);
        assertEquals(100, summary.samples());
        assertEquals(50.5, summary.meanMillis(), EPSILON);
        assertEquals(50.0, summary.p50Millis(), EPSILON);
        assertEquals(95.0, summary.p95Millis(), EPSILON);
        assertEquals(99.0, summary.p99Millis(), EPSILON);
        assertEquals(100.0, summary.maxMillis(), EPSILON);
        assertEquals(100_000_000L, ticks[0]);
    }

    @Test
    void summaryHandlesEmptyAndSingleSample() {
        assertEquals(TickTimeSummary.EMPTY, TickTimeSummary.of(new long[0]));
        final TickTimeSummary single = TickTimeSummary.of(new long[] {3_000_000L});
        assertEquals(3.0, single.p50Millis(), EPSILON);
        assertEquals(3.0, single.p99Millis(), EPSILON);
        assertThrows(IllegalArgumentException.class, () -> TickTimeSummary.percentile(new long[0], 0.5));
        assertThrows(IllegalArgumentException.class, () -> TickTimeSummary.percentile(new long[] {1L}, 0.0));
    }

    @Test
    void estimatorStartsAtFirstSampleAndConverges() {
        final TickLoadEstimator estimator = new TickLoadEstimator();
        estimator.record(10_000_000L, 0.5);
        assertEquals(10.0, estimator.ewmaMillis(), EPSILON);
        estimator.record(20_000_000L, 0.5);
        assertEquals(15.0, estimator.ewmaMillis(), EPSILON);
        for (int tick = 0; tick < 200; tick++) {
            estimator.record(40_000_000L, 0.5);
        }
        assertEquals(40.0, estimator.ewmaMillis(), 1.0E-6);
        assertEquals(202L, estimator.recordedTicks());
        assertEquals(40.0, estimator.lastTickMillis(), EPSILON);
    }

    @Test
    void estimatorCountsOnlyTicksOverBudgetWhenBudgetSet() {
        final TickLoadEstimator estimator = new TickLoadEstimator();
        estimator.record(60_000_000L, 0.5, 0L);
        estimator.record(50_000_000L, 0.5, 50_000_000L);
        estimator.record(50_000_001L, 0.5, 50_000_000L);
        estimator.record(70_000_000L, 0.5, 50_000_000L);
        assertEquals(2L, estimator.overBudgetTicks());
        assertEquals(4L, estimator.recordedTicks());
    }

    @Test
    void estimatorIgnoresNegativeDurations() {
        final TickLoadEstimator estimator = new TickLoadEstimator();
        estimator.record(-1L, 0.1);
        assertEquals(0L, estimator.recordedTicks());
    }

    @Test
    void summaryMatchesSortedReferenceOnRandomData() {
        final Random random = new Random(12345L);
        for (int round = 0; round < 50; round++) {
            final long[] ticks = new long[1 + random.nextInt(500)];
            for (int index = 0; index < ticks.length; index++) {
                ticks[index] = random.nextLong(1L, 200_000_000L);
            }
            final TickTimeSummary summary = TickTimeSummary.of(ticks);
            final long[] sorted = ticks.clone();
            java.util.Arrays.sort(sorted);
            assertEquals(sorted[sorted.length - 1] / 1.0E6, summary.maxMillis(), EPSILON);
            assertTrue(summary.p50Millis() <= summary.p95Millis());
            assertTrue(summary.p95Millis() <= summary.p99Millis());
            assertTrue(summary.p99Millis() <= summary.maxMillis());
        }
    }
}
