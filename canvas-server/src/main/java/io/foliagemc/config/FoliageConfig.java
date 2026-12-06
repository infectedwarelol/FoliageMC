package io.foliagemc.config;

import java.nio.file.Path;
import java.util.List;
import java.util.TreeMap;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class FoliageConfig {
    public static final Logger LOGGER = LoggerFactory.getLogger("FoliageMC");
    public static final Path DEFAULT_DIRECTORY = Path.of("config", "foliagemc");

    public static final String CONFIG = "config.yml";
    public static final String REGIONS = "regions.yml";
    public static final String SCHEDULER = "scheduler.yml";
    public static final String CHUNK_THREADING = "chunk-threading.yml";
    public static final String TICK_BUDGET = "tick-budget.yml";
    public static final String PLUGIN_COMPATIBILITY = "plugin-compatibility.yml";
    public static final String MEMORY = "memory.yml";
    public static final String NETWORKING = "networking.yml";
    public static final String DIAGNOSTICS = "diagnostics.yml";

    public static final ConfigKey<String> METRICS_WINDOW = ConfigKey.choice(CONFIG, "metrics.window", "1m",
        Set.of("5s", "15s", "1m", "5m", "15m"),
        "Tick-time window used by /foliagemc status and /foliagemc regions.", ReloadPolicy.HOT);
    public static final ConfigKey<Double> METRICS_EWMA_ALPHA = ConfigKey.decimal(CONFIG, "metrics.ewma-alpha", 0.1, 0.001, 1.0,
        "Smoothing factor of the per-region tick-time EWMA workload estimate. Higher reacts faster.", ReloadPolicy.HOT);
    public static final ConfigKey<Integer> METRICS_REGION_LIST_LIMIT = ConfigKey.integer(CONFIG, "metrics.region-list-limit", 10, 1, 1000,
        "Maximum number of regions printed by /foliagemc regions.", ReloadPolicy.HOT);
    public static final ConfigKey<Boolean> SCHEDULER_ROUTE_LEGACY_CALLS = ConfigKey.bool(SCHEDULER, "bukkit-scheduler.route-legacy-calls", false,
        "Route BukkitScheduler calls, which Folia rejects, to the global region scheduler (sync tasks) and the async scheduler (async tasks). "
            + "Sync tasks run on the global region, not on a world region, so they still cannot touch world state. Applies to tasks scheduled after a reload.",
        ReloadPolicy.HOT);
    public static final ConfigKey<Integer> SCHEDULER_MAX_PENDING_PER_PLUGIN = ConfigKey.integer(SCHEDULER, "bukkit-scheduler.max-pending-per-plugin", 10_000, 1, 10_000_000,
        "Maximum routed BukkitScheduler tasks one plugin may have pending. Further submissions are rejected with an exception and a log line naming the plugin.",
        ReloadPolicy.HOT);
    public static final ConfigKey<String> TICK_BUDGET_MODE = ConfigKey.choice(TICK_BUDGET, "budget.mode", "off", Set.of("off", "observe"),
        "off records nothing; observe counts region ticks longer than budget.budget-ms and shows the count in /foliagemc regions. No system is ever deferred.",
        ReloadPolicy.HOT);
    public static final ConfigKey<Integer> TICK_BUDGET_MS = ConfigKey.integer(TICK_BUDGET, "budget.budget-ms", 50, 1, 1000,
        "Per-region tick budget in milliseconds used by observe mode.", ReloadPolicy.HOT);
    public static final ConfigKey<Integer> LOCATOR_BAR_UPDATE_INTERVAL = ConfigKey.integer(NETWORKING, "locator-bar.update-interval-ticks", 1, 1, 100,
        "Minimum ticks between locator bar (waypoint) updates sent for one moving player. 1 matches vanilla: every movement updates every other player's locator bar, which costs players squared per tick. Higher values cap that cost; a pending update is always sent once the interval passes.",
        ReloadPolicy.HOT);
    public static final ConfigKey<Boolean> DIAGNOSTICS_LOG_CONFIG_PROBLEMS = ConfigKey.bool(DIAGNOSTICS, "config.log-problems-on-load", true,
        "Log every invalid or ignored configuration value when FoliageMC configuration loads or reloads.", ReloadPolicy.HOT);

    private static final List<ConfigFileSpec> SPECS = List.of(
        spec(CONFIG, "FoliageMC main configuration.", METRICS_WINDOW, METRICS_EWMA_ALPHA, METRICS_REGION_LIST_LIMIT),
        spec(REGIONS, "FoliageMC region settings."),
        spec(SCHEDULER, "FoliageMC scheduler and plugin-scheduler routing settings.", SCHEDULER_ROUTE_LEGACY_CALLS, SCHEDULER_MAX_PENDING_PER_PLUGIN),
        spec(CHUNK_THREADING, "FoliageMC chunk lane settings. Lanes are off by default."),
        spec(TICK_BUDGET, "FoliageMC tick budget settings. Budgeting is off by default.", TICK_BUDGET_MODE, TICK_BUDGET_MS),
        spec(PLUGIN_COMPATIBILITY, "FoliageMC plugin compatibility settings."),
        spec(MEMORY, "FoliageMC memory settings."),
        spec(NETWORKING, "FoliageMC networking settings.", LOCATOR_BAR_UPDATE_INTERVAL),
        spec(DIAGNOSTICS, "FoliageMC diagnostics settings.", DIAGNOSTICS_LOG_CONFIG_PROBLEMS)
    );

    private static final AtomicReference<FoliageSettings> CURRENT = new AtomicReference<>(FoliageSettings.defaults(SPECS));
    private static final AtomicReference<Path> DIRECTORY = new AtomicReference<>(DEFAULT_DIRECTORY);
    private static final AtomicBoolean LOADED = new AtomicBoolean();

    private FoliageConfig() {
    }

    public static List<ConfigFileSpec> specs() {
        return SPECS;
    }

    public static FoliageSettings settings() {
        return CURRENT.get();
    }

    public static <T> T get(final ConfigKey<T> key) {
        return CURRENT.get().get(key);
    }

    public static FoliageSettings load(final Path directory) {
        DIRECTORY.set(directory);
        LOADED.set(false);
        return applyLoad();
    }

    public static FoliageSettings reload() {
        return applyLoad();
    }

    private static FoliageSettings applyLoad() {
        final @Nullable FoliageSettings previous = LOADED.get() ? CURRENT.get() : null;
        final FoliageSettings settings = ConfigLoader.load(DIRECTORY.get(), SPECS, previous);
        CURRENT.set(settings);
        LOADED.set(true);
        if (settings.get(DIAGNOSTICS_LOG_CONFIG_PROBLEMS)) {
            for (final String problem : settings.problems()) {
                LOGGER.warn(problem);
            }
        }
        return settings;
    }

    private static ConfigFileSpec spec(final String fileName, final String header, final ConfigKey<?>... keys) {
        return new ConfigFileSpec(fileName, 1, header, List.of(keys), new TreeMap<>());
    }
}
