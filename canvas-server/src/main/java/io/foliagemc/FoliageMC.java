package io.foliagemc;

import io.foliagemc.config.FoliageConfig;
import java.nio.file.Path;
import java.util.List;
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
        return "not available in this build";
    }

    public static List<String> diagnosticsSummary() {
        return List.of();
    }
}
