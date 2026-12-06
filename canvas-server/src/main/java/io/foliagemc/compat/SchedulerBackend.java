package io.foliagemc.compat;

import org.bukkit.plugin.Plugin;

public interface SchedulerBackend {
    long NO_REPEAT = -1L;

    Handle schedule(Plugin plugin, boolean sync, Runnable body, long delayTicks, long periodTicks);

    interface Handle {
        void cancel();
    }
}
