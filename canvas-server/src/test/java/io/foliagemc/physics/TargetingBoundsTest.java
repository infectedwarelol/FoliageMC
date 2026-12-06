package io.foliagemc.physics;

import java.util.Random;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TargetingBoundsTest {
    private static boolean vanillaRangeCheckPasses(final double range, final double modifier, final double distanceSqr) {
        final double visibilityDistance = Math.max(range * modifier, 2.0);
        return distanceSqr <= visibilityDistance * visibilityDistance;
    }

    @Test
    void neverRejectsATargetTheVanillaRangeCheckWouldAccept() {
        final Random random = new Random(42L);
        for (int round = 0; round < 1_000_000; round++) {
            final double range = random.nextInt(8) == 0 ? random.nextDouble(0.0, 2.0) : random.nextDouble(0.0, 128.0);
            final boolean testInvisible = random.nextBoolean();
            final double modifier = testInvisible ? Math.clamp(random.nextDouble(-1.0, 12.0), 0.0, 10.0) : 1.0;
            final double distanceSqr = Math.pow(random.nextDouble(0.0, 1500.0), 2);
            final double bound = TargetingBounds.maxTestDistanceSqr(range, testInvisible);
            if (range > 0.0 && distanceSqr > bound) {
                assertFalse(vanillaRangeCheckPasses(range, modifier, distanceSqr), () -> range + " " + modifier + " " + distanceSqr);
            }
        }
    }

    @Test
    void boundIsTightAtTheMaximumModifier() {
        assertEquals(160.0 * 160.0, TargetingBounds.maxTestDistanceSqr(16.0, true), 1.0E-9);
        assertEquals(16.0 * 16.0, TargetingBounds.maxTestDistanceSqr(16.0, false), 1.0E-9);
        assertEquals(4.0, TargetingBounds.maxTestDistanceSqr(0.1, false), 1.0E-9);
        assertTrue(vanillaRangeCheckPasses(16.0, 10.0, 160.0 * 160.0));
    }

    @Test
    void disabledRangeMeansNoBound() {
        assertEquals(-1.0, TargetingBounds.maxTestDistanceSqr(-1.0, true));
        assertEquals(-1.0, TargetingBounds.maxTestDistanceSqr(0.0, false));
        assertEquals(-1.0, TargetingBounds.maxTestDistanceSqr(Double.NaN, false));
    }
}
