package io.foliagemc;

import io.foliagemc.compat.FoliaSchedulerBridge;
import io.foliagemc.config.FoliageConfig;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

public final class FoliageMC {
    private static final AtomicBoolean BOOTSTRAPPED = new AtomicBoolean();

    private FoliageMC() {
    }

    public static void bootstrap() {
        bootstrap(FoliageConfig.DEFAULT_DIRECTORY);
    }

    public static void bootstrap(final Path configDirectory) {
        if (!BOOTSTRAPPED.compareAndSet(false, true)) {
            return;
        }
        FoliageConfig.load(configDirectory);
        FoliageConfig.LOGGER.info("FoliageMC configuration loaded from {}", configDirectory.toAbsolutePath().normalize());
    }

    public static String featureSummary() {
        return "chunk lanes " + lanesSummary() + "; plugin scheduler routing " + schedulerSummary();
    }

    public static String lanesSummary() {
        return "not available in this build";
    }

    public static String schedulerSummary() {
        final FoliaSchedulerBridge bridge = FoliaSchedulerBridge.get();
        return (bridge.isEnabled() ? "enabled" : "disabled") + ", " + bridge.pendingCount() + " routed task(s) pending";
    }

    public static List<String> diagnosticsSummary() {
        final List<String> lines = new ArrayList<>();
        for (final Map.Entry<String, FoliaSchedulerBridge.PluginStats.Snapshot> entry : FoliaSchedulerBridge.get().statsSnapshot().entrySet()) {
            final FoliaSchedulerBridge.PluginStats.Snapshot stats = entry.getValue();
            lines.add("BukkitScheduler " + entry.getKey() + ": sync " + stats.syncSubmitted() + ", async " + stats.asyncSubmitted()
                + ", executed " + stats.executed() + ", failed " + stats.failed() + ", rejected " + stats.rejected());
        }
        return lines;
    }
}
