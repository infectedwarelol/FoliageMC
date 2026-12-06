package io.foliagemc.physics;

public final class TargetingBounds {
    public static final double MAX_VISIBILITY_MODIFIER = 10.0;
    public static final double MIN_VISIBILITY_DISTANCE = 2.0;

    private TargetingBounds() {
    }

    public static double maxTestDistanceSqr(final double range, final boolean testInvisible) {
        if (!(range > 0.0)) {
            return -1.0;
        }
        final double distance = Math.max(range * (testInvisible ? MAX_VISIBILITY_MODIFIER : 1.0), MIN_VISIBILITY_DISTANCE);
        return distance * distance;
    }
}
