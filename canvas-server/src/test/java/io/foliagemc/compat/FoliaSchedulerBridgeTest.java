package io.foliagemc.compat;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FoliaSchedulerBridgeTest {
    private FakeBackend backend;
    private FoliaSchedulerBridge bridge;
    private Plugin plugin;
    private final AtomicBoolean pluginEnabled = new AtomicBoolean(true);
    private int maxPending = 100;

    @BeforeEach
    void setUp() {
        this.backend = new FakeBackend();
        this.bridge = new FoliaSchedulerBridge(this.backend, () -> true, () -> this.maxPending);
        this.plugin = mock(Plugin.class);
        when(this.plugin.getName()).thenReturn("TestPlugin");
        when(this.plugin.getLogger()).thenReturn(Logger.getLogger("TestPlugin"));
        when(this.plugin.isEnabled()).thenAnswer(invocation -> this.pluginEnabled.get());
    }

    @Test
    void routesSyncAndAsyncWithTheirTiming() {
        final AtomicInteger runs = new AtomicInteger();
        this.bridge.submit(1, this.plugin, true, 5L, -1L, runs::incrementAndGet, () -> { });
        this.bridge.submit(2, this.plugin, false, 0L, 20L, runs::incrementAndGet, () -> { });
        assertEquals(2, this.backend.scheduled.size());
        assertTrue(this.backend.scheduled.get(0).sync);
        assertEquals(5L, this.backend.scheduled.get(0).delay);
        assertEquals(SchedulerBackend.NO_REPEAT, this.backend.scheduled.get(0).period);
        assertFalse(this.backend.scheduled.get(1).sync);
        assertEquals(20L, this.backend.scheduled.get(1).period);
    }

    @Test
    void oneShotTaskIsForgottenAfterRunning() {
        final AtomicInteger runs = new AtomicInteger();
        this.bridge.submit(1, this.plugin, true, 0L, -1L, runs::incrementAndGet, () -> { });
        assertTrue(this.bridge.isQueued(1));
        this.backend.scheduled.getFirst().fire();
        assertEquals(1, runs.get());
        assertFalse(this.bridge.isQueued(1));
        assertEquals(0, this.bridge.pendingCount(this.plugin));
        this.backend.scheduled.getFirst().fire();
        assertEquals(1, runs.get());
    }

    @Test
    void cancelStopsRepeatingTaskAndMarksBukkitTask() {
        final AtomicInteger runs = new AtomicInteger();
        final AtomicBoolean marked = new AtomicBoolean();
        this.bridge.submit(7, this.plugin, true, 1L, 1L, runs::incrementAndGet, () -> marked.set(true));
        final FakeBackend.Scheduled scheduled = this.backend.scheduled.getFirst();
        scheduled.fire();
        scheduled.fire();
        assertTrue(this.bridge.cancel(7));
        scheduled.fire();
        assertEquals(2, runs.get());
        assertTrue(marked.get());
        assertTrue(scheduled.cancelled);
        assertFalse(this.bridge.cancel(7));
    }

    @Test
    void cancelAllOnlyTouchesOwnerPlugin() {
        final Plugin other = mock(Plugin.class);
        when(other.getName()).thenReturn("Other");
        when(other.isEnabled()).thenReturn(true);
        this.bridge.submit(1, this.plugin, true, 1L, 1L, () -> { }, () -> { });
        this.bridge.submit(2, this.plugin, false, 1L, -1L, () -> { }, () -> { });
        this.bridge.submit(3, other, true, 1L, 1L, () -> { }, () -> { });
        assertEquals(2, this.bridge.cancelAll(this.plugin));
        assertEquals(1, this.bridge.pendingCount());
        assertTrue(this.bridge.isQueued(3));
    }

    @Test
    void disabledPluginTasksStopAndAreReleased() {
        final AtomicInteger runs = new AtomicInteger();
        this.bridge.submit(1, this.plugin, true, 1L, 1L, runs::incrementAndGet, () -> { });
        this.pluginEnabled.set(false);
        this.backend.scheduled.getFirst().fire();
        assertEquals(0, runs.get());
        assertEquals(0, this.bridge.pendingCount());
        this.bridge.submit(2, this.plugin, true, 1L, 1L, runs::incrementAndGet, () -> { });
        this.bridge.onPluginDisable(this.plugin);
        assertEquals(0, this.bridge.pendingCount());
        assertTrue(this.backend.scheduled.get(1).cancelled);
    }

    @Test
    void exceptionsAreLoggedAndRepeatingTaskContinues() {
        final AtomicInteger runs = new AtomicInteger();
        this.bridge.submit(1, this.plugin, true, 1L, 1L, () -> {
            runs.incrementAndGet();
            throw new IllegalStateException("boom");
        }, () -> { });
        this.backend.scheduled.getFirst().fire();
        this.backend.scheduled.getFirst().fire();
        assertEquals(2, runs.get());
        assertEquals(2L, this.bridge.statsSnapshot().get("TestPlugin").failed());
        assertTrue(this.bridge.isQueued(1));
    }

    @Test
    void overflowIsRejectedWithDiagnostic() {
        this.maxPending = 2;
        this.bridge.submit(1, this.plugin, true, 1L, 1L, () -> { }, () -> { });
        this.bridge.submit(2, this.plugin, true, 1L, 1L, () -> { }, () -> { });
        final IllegalStateException rejected = assertThrows(IllegalStateException.class,
            () -> this.bridge.submit(3, this.plugin, true, 1L, 1L, () -> { }, () -> { }));
        assertTrue(rejected.getMessage().contains("TestPlugin"));
        assertEquals(1L, this.bridge.statsSnapshot().get("TestPlugin").rejected());
        this.bridge.cancel(1);
        this.bridge.submit(4, this.plugin, true, 1L, 1L, () -> { }, () -> { });
        assertEquals(2, this.bridge.pendingCount(this.plugin));
    }

    @Test
    void backendFailureReleasesSlot() {
        final FoliaSchedulerBridge failing = new FoliaSchedulerBridge((plugin, sync, body, delay, period) -> {
            throw new IllegalArgumentException("rejected by backend");
        }, () -> true, () -> 10);
        assertThrows(IllegalArgumentException.class, () -> failing.submit(1, this.plugin, true, 1L, -1L, () -> { }, () -> { }));
        assertEquals(0, failing.pendingCount(this.plugin));
        assertEquals(0, failing.pendingCount());
    }

    @Test
    void concurrentSubmitRunCancelKeepsCountsConsistent() throws InterruptedException {
        this.maxPending = 1_000_000;
        final int threads = 4;
        final int perThread = 2_000;
        final ExecutorService executor = Executors.newFixedThreadPool(threads);
        final CountDownLatch start = new CountDownLatch(1);
        final AtomicInteger nextId = new AtomicInteger(1);
        for (int worker = 0; worker < threads; worker++) {
            final long seed = 12345L + worker;
            executor.execute(() -> {
                final Random random = new Random(seed);
                try {
                    start.await();
                } catch (final InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    return;
                }
                for (int index = 0; index < perThread; index++) {
                    final int id = nextId.getAndIncrement();
                    this.bridge.submit(id, this.plugin, random.nextBoolean(), 1L, random.nextBoolean() ? 1L : -1L, () -> { }, () -> { });
                    if (random.nextBoolean()) {
                        this.bridge.cancel(id);
                    }
                }
            });
        }
        start.countDown();
        executor.shutdown();
        assertTrue(executor.awaitTermination(30, TimeUnit.SECONDS));
        for (final FakeBackend.Scheduled scheduled : this.backend.snapshot()) {
            scheduled.fire();
        }
        this.bridge.cancelAll(this.plugin);
        assertEquals(0, this.bridge.pendingCount());
        assertEquals(0, this.bridge.pendingCount(this.plugin));
    }

    private static final class FakeBackend implements SchedulerBackend {
        private final List<Scheduled> scheduled = new CopyOnWriteArrayList<>();

        @Override
        public Handle schedule(final Plugin plugin, final boolean sync, final Runnable body, final long delayTicks, final long periodTicks) {
            final Scheduled entry = new Scheduled(sync, body, delayTicks, periodTicks);
            this.scheduled.add(entry);
            return () -> entry.cancelled = true;
        }

        List<Scheduled> snapshot() {
            return new ArrayList<>(this.scheduled);
        }

        private static final class Scheduled {
            private final boolean sync;
            private final Runnable body;
            private final long delay;
            private final long period;
            private volatile boolean cancelled;

            private Scheduled(final boolean sync, final Runnable body, final long delay, final long period) {
                this.sync = sync;
                this.body = body;
                this.delay = delay;
                this.period = period;
            }

            void fire() {
                if (!this.cancelled) {
                    this.body.run();
                }
            }
        }
    }
}
