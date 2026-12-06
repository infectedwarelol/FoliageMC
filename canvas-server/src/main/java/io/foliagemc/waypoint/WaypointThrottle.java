package io.foliagemc.waypoint;

import io.foliagemc.config.FoliageConfig;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.waypoints.ServerWaypointManager;
import net.minecraft.world.entity.LivingEntity;

public final class WaypointThrottle {
    private static final long NEVER = -1_000_000L;

    private long lastBroadcastTick = NEVER;
    private long lastRefreshTick = NEVER;
    private boolean broadcastPending;
    private boolean refreshPending;

    public static int interval() {
        return FoliageConfig.get(FoliageConfig.LOCATOR_BAR_UPDATE_INTERVAL);
    }

    public boolean allowBroadcast(final LivingEntity entity) {
        return this.allowBroadcast(entity.tickCount, interval());
    }

    public boolean allowRefresh(final LivingEntity entity) {
        return this.allowRefresh(entity.tickCount, interval());
    }

    boolean allowBroadcast(final long tick, final int interval) {
        if (interval > 1 && tick - this.lastBroadcastTick < interval) {
            this.broadcastPending = true;
            return false;
        }
        this.lastBroadcastTick = tick;
        this.broadcastPending = false;
        return true;
    }

    boolean allowRefresh(final long tick, final int interval) {
        if (interval > 1 && tick - this.lastRefreshTick < interval) {
            this.refreshPending = true;
            return false;
        }
        this.lastRefreshTick = tick;
        this.refreshPending = false;
        return true;
    }

    boolean broadcastDue(final long tick, final int interval) {
        return this.broadcastPending && tick - this.lastBroadcastTick >= interval;
    }

    boolean refreshDue(final long tick, final int interval) {
        return this.refreshPending && tick - this.lastRefreshTick >= interval;
    }

    public void flush(final LivingEntity entity, final ServerWaypointManager manager) {
        if (!this.broadcastPending && !this.refreshPending) {
            return;
        }
        final long tick = entity.tickCount;
        final int interval = interval();
        if (this.broadcastDue(tick, interval)) {
            manager.updateWaypoint(entity);
        }
        if (entity instanceof final ServerPlayer player && this.refreshDue(tick, interval)) {
            manager.updatePlayer(player);
        }
    }
}
