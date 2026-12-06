package io.foliagemc.compat;

import io.foliagemc.config.FoliageConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.logging.Level;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;

public final class FoliaSchedulerBridge {
    private static volatile FoliaSchedulerBridge instance = new FoliaSchedulerBridge(
        new FoliaSchedulerBackend(),
        () -> FoliageConfig.get(FoliageConfig.SCHEDULER_ROUTE_LEGACY_CALLS),
        () -> FoliageConfig.get(FoliageConfig.SCHEDULER_MAX_PENDING_PER_PLUGIN)
    );

    private final SchedulerBackend backend;
    private final BooleanSupplier enabled;
    private final IntSupplier maxPendingPerPlugin;
    private final Map<Integer, Entry> entries = new ConcurrentHashMap<>();
    private final Map<Plugin, AtomicInteger> pendingByPlugin = new ConcurrentHashMap<>();
    private final Map<String, PluginStats> statsByPlugin = new ConcurrentHashMap<>();

    public FoliaSchedulerBridge(final SchedulerBackend backend, final BooleanSupplier enabled, final IntSupplier maxPendingPerPlugin) {
        this.backend = backend;
        this.enabled = enabled;
        this.maxPendingPerPlugin = maxPendingPerPlugin;
    }

    public static FoliaSchedulerBridge get() {
        return instance;
    }

    static void install(final FoliaSchedulerBridge bridge) {
        instance = bridge;
    }

    public static boolean routingEnabled() {
        return instance.isEnabled();
    }

    public boolean isEnabled() {
        return this.enabled.getAsBoolean();
    }

    public void submit(final int taskId, final Plugin plugin, final boolean sync, final long delayTicks, final long periodTicks,
                       final Runnable body, final Runnable markCancelled) {
        final PluginStats stats = this.stats(plugin);
        final AtomicInteger pending = this.pendingByPlugin.computeIfAbsent(plugin, ignored -> new AtomicInteger());
        final int limit = this.maxPendingPerPlugin.getAsInt();
        if (pending.incrementAndGet() > limit) {
            pending.decrementAndGet();
            stats.rejected.increment();
            final String message = "FoliageMC rejected BukkitScheduler task #" + taskId + " from " + plugin.getName()
                + ": plugin already has " + limit + " pending routed tasks (scheduler.yml bukkit-scheduler.max-pending-per-plugin)";
            plugin.getLogger().warning(message);
            throw new IllegalStateException(message);
        }
        final Entry entry = new Entry(taskId, plugin, periodTicks > 0L, markCancelled, body);
        if (this.entries.putIfAbsent(taskId, entry) != null) {
            pending.decrementAndGet();
            throw new IllegalStateException("Duplicate BukkitScheduler task id " + taskId);
        }
        (sync ? stats.sync : stats.async).increment();
        final SchedulerBackend.Handle handle;
        try {
            handle = this.backend.schedule(plugin, sync, () -> this.execute(entry, stats), Math.max(0L, delayTicks),
                periodTicks > 0L ? periodTicks : SchedulerBackend.NO_REPEAT);
        } catch (final RuntimeException exception) {
            this.remove(entry);
            throw exception;
        }
        entry.handle = handle;
        if (entry.cancelled.get()) {
            handle.cancel();
        }
    }

    public boolean cancel(final int taskId) {
        final @Nullable Entry entry = this.entries.get(taskId);
        if (entry == null) {
            return false;
        }
        this.cancelEntry(entry);
        return true;
    }

    public int cancelAll(final Plugin plugin) {
        final List<Entry> owned = new ArrayList<>();
        for (final Entry entry : this.entries.values()) {
            if (entry.plugin == plugin) {
                owned.add(entry);
            }
        }
        for (final Entry entry : owned) {
            this.cancelEntry(entry);
        }
        return owned.size();
    }

    public void onPluginDisable(final Plugin plugin) {
        this.cancelAll(plugin);
        this.pendingByPlugin.remove(plugin);
    }

    public boolean isQueued(final int taskId) {
        final @Nullable Entry entry = this.entries.get(taskId);
        return entry != null && !entry.cancelled.get() && (entry.repeating || entry.running.get() == 0);
    }

    public boolean isRunning(final int taskId) {
        final @Nullable Entry entry = this.entries.get(taskId);
        return entry != null && entry.running.get() > 0;
    }

    public int pendingCount() {
        return this.entries.size();
    }

    public int pendingCount(final Plugin plugin) {
        final @Nullable AtomicInteger pending = this.pendingByPlugin.get(plugin);
        return pending == null ? 0 : pending.get();
    }

    public Map<String, PluginStats.Snapshot> statsSnapshot() {
        final Map<String, PluginStats.Snapshot> snapshot = new java.util.TreeMap<>();
        for (final Map.Entry<String, PluginStats> entry : this.statsByPlugin.entrySet()) {
            snapshot.put(entry.getKey(), entry.getValue().snapshot());
        }
        return snapshot;
    }

    private PluginStats stats(final Plugin plugin) {
        return this.statsByPlugin.computeIfAbsent(plugin.getName(), ignored -> new PluginStats());
    }

    private void execute(final Entry entry, final PluginStats stats) {
        if (entry.cancelled.get()) {
            return;
        }
        if (!entry.plugin.isEnabled()) {
            this.cancelEntry(entry);
            return;
        }
        entry.running.incrementAndGet();
        try {
            entry.body.run();
            stats.executed.increment();
        } catch (final Throwable thrown) {
            stats.failed.increment();
            entry.plugin.getLogger().log(Level.WARNING, "Task #" + entry.taskId + " for " + entry.plugin.getName() + " generated an exception", thrown);
        } finally {
            entry.running.decrementAndGet();
            if (!entry.repeating && entry.cancelled.compareAndSet(false, true)) {
                this.remove(entry);
            }
        }
    }

    private void cancelEntry(final Entry entry) {
        if (!entry.cancelled.compareAndSet(false, true)) {
            return;
        }
        entry.markCancelled.run();
        final SchedulerBackend.@Nullable Handle handle = entry.handle;
        if (handle != null) {
            handle.cancel();
        }
        this.remove(entry);
    }

    private void remove(final Entry entry) {
        if (this.entries.remove(entry.taskId, entry)) {
            final @Nullable AtomicInteger pending = this.pendingByPlugin.get(entry.plugin);
            if (pending != null) {
                pending.decrementAndGet();
            }
        }
    }

    private static final class Entry {
        private final int taskId;
        private final Plugin plugin;
        private final boolean repeating;
        private final Runnable markCancelled;
        private final Runnable body;
        private final AtomicBoolean cancelled = new AtomicBoolean();
        private final AtomicInteger running = new AtomicInteger();
        private volatile SchedulerBackend.@Nullable Handle handle;

        private Entry(final int taskId, final Plugin plugin, final boolean repeating, final Runnable markCancelled, final Runnable body) {
            this.taskId = taskId;
            this.plugin = plugin;
            this.repeating = repeating;
            this.markCancelled = markCancelled;
            this.body = body;
        }
    }

    public static final class PluginStats {
        private final LongAdder sync = new LongAdder();
        private final LongAdder async = new LongAdder();
        private final LongAdder executed = new LongAdder();
        private final LongAdder failed = new LongAdder();
        private final LongAdder rejected = new LongAdder();

        Snapshot snapshot() {
            return new Snapshot(this.sync.sum(), this.async.sum(), this.executed.sum(), this.failed.sum(), this.rejected.sum());
        }

        public record Snapshot(long syncSubmitted, long asyncSubmitted, long executed, long failed, long rejected) {
        }
    }
}
