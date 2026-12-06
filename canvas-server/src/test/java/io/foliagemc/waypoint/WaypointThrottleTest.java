package io.foliagemc.waypoint;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WaypointThrottleTest {
    @Test
    void intervalOneAllowsEveryUpdate() {
        final WaypointThrottle throttle = new WaypointThrottle();
        for (long tick = 0; tick < 10; tick++) {
            assertTrue(throttle.allowBroadcast(tick, 1));
            assertTrue(throttle.allowBroadcast(tick, 1));
            assertTrue(throttle.allowRefresh(tick, 1));
            assertFalse(throttle.broadcastDue(tick, 1));
        }
    }

    @Test
    void throttledUpdateIsDeliveredOnceIntervalPasses() {
        final WaypointThrottle throttle = new WaypointThrottle();
        assertTrue(throttle.allowBroadcast(100, 5));
        assertFalse(throttle.allowBroadcast(101, 5));
        assertFalse(throttle.allowBroadcast(104, 5));
        assertFalse(throttle.broadcastDue(104, 5));
        assertTrue(throttle.broadcastDue(105, 5));
        assertTrue(throttle.allowBroadcast(105, 5));
        assertFalse(throttle.broadcastDue(110, 5));
    }

    @Test
    void refreshAndBroadcastAreIndependent() {
        final WaypointThrottle throttle = new WaypointThrottle();
        assertTrue(throttle.allowRefresh(0, 4));
        assertTrue(throttle.allowBroadcast(1, 4));
        assertFalse(throttle.allowRefresh(2, 4));
        assertTrue(throttle.refreshDue(4, 4));
        assertFalse(throttle.broadcastDue(4, 4));
    }

    @Test
    void firstUpdateIsNeverThrottled() {
        final WaypointThrottle throttle = new WaypointThrottle();
        assertTrue(throttle.allowBroadcast(0, 100));
        assertTrue(new WaypointThrottle().allowRefresh(0, 100));
    }
}
