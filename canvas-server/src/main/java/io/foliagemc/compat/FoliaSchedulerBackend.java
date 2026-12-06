package io.foliagemc.compat;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.concurrent.TimeUnit;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

public final class FoliaSchedulerBackend implements SchedulerBackend {
    private static final long MILLIS_PER_TICK = 50L;

    @Override
    public Handle schedule(final Plugin plugin, final boolean sync, final Runnable body, final long delayTicks, final long periodTicks) {
        final ScheduledTask task;
        if (sync) {
            if (periodTicks > 0L) {
                task = Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, ignored -> body.run(), Math.max(1L, delayTicks), periodTicks);
            } else if (delayTicks > 0L) {
                task = Bukkit.getGlobalRegionScheduler().runDelayed(plugin, ignored -> body.run(), delayTicks);
            } else {
                task = Bukkit.getGlobalRegionScheduler().run(plugin, ignored -> body.run());
            }
        } else {
            if (periodTicks > 0L) {
                task = Bukkit.getAsyncScheduler().runAtFixedRate(plugin, ignored -> body.run(),
                    Math.max(1L, delayTicks * MILLIS_PER_TICK), periodTicks * MILLIS_PER_TICK, TimeUnit.MILLISECONDS);
            } else if (delayTicks > 0L) {
                task = Bukkit.getAsyncScheduler().runDelayed(plugin, ignored -> body.run(), delayTicks * MILLIS_PER_TICK, TimeUnit.MILLISECONDS);
            } else {
                task = Bukkit.getAsyncScheduler().runNow(plugin, ignored -> body.run());
            }
        }
        return task::cancel;
    }
}
