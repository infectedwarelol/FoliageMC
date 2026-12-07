package io.foliagemc.waypoint;

import io.foliagemc.config.FoliageConfig;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.waypoints.ServerWaypointManager;
import net.minecraft.world.entity.LivingEntity;

public final class WaypointThrottle {
    private static final long NEVER = -1_000_000L;
    private static final long NO_POSITION = Long.MIN_VALUE;
    static final int MAX_UNCHANGED_SKIPS = 20;

    private long lastBroadcastTick = NEVER;
    private long lastRefreshTick = NEVER;
    private boolean broadcastPending;
    private boolean refreshPending;
    private long lastBroadcastPosition = NO_POSITION;
    private long lastRefreshPosition = NO_POSITION;
    private int unchangedBroadcastSkips;
    private int unchangedRefreshSkips;

    public static int interval() {
        return FoliageConfig.get(FoliageConfig.LOCATOR_BAR_UPDATE_INTERVAL);
    }

    public boolean allowBroadcast(final LivingEntity entity) {
        return this.allowBroadcast(entity.tickCount, interval(), entity.blockPosition().asLong());
    }

    public boolean allowRefresh(final LivingEntity entity) {
        return this.allowRefresh(entity.tickCount, interval(), entity.blockPosition().asLong());
    }

    boolean allowBroadcast(final long tick, final int interval) {
        return this.allowBroadcast(tick, interval, NO_POSITION);
    }

    boolean allowRefresh(final long tick, final int interval) {
        return this.allowRefresh(tick, interval, NO_POSITION);
    }

    boolean allowBroadcast(final long tick, final int interval, final long position) {
        if (interval > 1 && tick - this.lastBroadcastTick < interval) {
            this.broadcastPending = true;
            return false;
        }
        this.lastBroadcastTick = tick;
        this.broadcastPending = false;
        if (interval > 1 && position != NO_POSITION && position == this.lastBroadcastPosition && this.unchangedBroadcastSkips < MAX_UNCHANGED_SKIPS) {
            this.unchangedBroadcastSkips++;
            return false;
        }
        this.lastBroadcastPosition = position;
        this.unchangedBroadcastSkips = 0;
        return true;
    }

    boolean allowRefresh(final long tick, final int interval, final long position) {
        if (interval > 1 && tick - this.lastRefreshTick < interval) {
            this.refreshPending = true;
            return false;
        }
        this.lastRefreshTick = tick;
        this.refreshPending = false;
        if (interval > 1 && position != NO_POSITION && position == this.lastRefreshPosition && this.unchangedRefreshSkips < MAX_UNCHANGED_SKIPS) {
            this.unchangedRefreshSkips++;
            return false;
        }
        this.lastRefreshPosition = position;
        this.unchangedRefreshSkips = 0;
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
