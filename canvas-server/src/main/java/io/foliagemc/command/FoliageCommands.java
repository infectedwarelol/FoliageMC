package io.foliagemc.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import io.foliagemc.FoliageMC;
import io.foliagemc.config.FoliageConfig;
import io.foliagemc.config.FoliageSettings;
import io.foliagemc.metrics.MetricsCollector;
import io.foliagemc.metrics.RegionMetrics;
import io.foliagemc.metrics.TickTimeSummary;
import io.papermc.paper.ServerBuildInfo;
import io.papermc.paper.threadedregions.RegionizedServer;
import io.papermc.paper.threadedregions.TickRegions;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryUsage;
import java.lang.management.ThreadInfo;
import java.lang.management.ThreadMXBean;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

public final class FoliageCommands {
    public static final String ROOT = "foliagemc";
    public static final List<String> SUBCOMMANDS = List.of(
        "version", "reload", "status", "regions", "chunks", "lanes", "scheduler", "threads", "memory", "profiler", "diagnostics"
    );

    private FoliageCommands() {
    }

    public static void register(final CommandDispatcher<CommandSourceStack> dispatcher) {
        final LiteralArgumentBuilder<CommandSourceStack> root = literal(ROOT)
            .requires(source -> SUBCOMMANDS.stream().anyMatch(name -> permission(name).test(source)))
            .executes(FoliageCommands::help);
        root.then(literal("version").requires(permission("version")).executes(FoliageCommands::version));
        root.then(literal("reload").requires(permission("reload")).executes(FoliageCommands::reload));
        root.then(literal("status").requires(permission("status")).executes(FoliageCommands::status));
        root.then(literal("regions").requires(permission("regions"))
            .executes(context -> regions(context, FoliageConfig.get(FoliageConfig.METRICS_REGION_LIST_LIMIT)))
            .then(argument("limit", IntegerArgumentType.integer(1, 1000))
                .executes(context -> regions(context, IntegerArgumentType.getInteger(context, "limit")))));
        root.then(literal("chunks").requires(permission("chunks"))
            .executes(FoliageCommands::chunksHere)
            .then(argument("world", StringArgumentType.string())
                .then(argument("chunkX", IntegerArgumentType.integer())
                    .then(argument("chunkZ", IntegerArgumentType.integer())
                        .executes(FoliageCommands::chunksAt)))));
        root.then(literal("lanes").requires(permission("lanes")).executes(FoliageCommands::lanes));
        root.then(literal("scheduler").requires(permission("scheduler")).executes(FoliageCommands::scheduler));
        root.then(literal("threads").requires(permission("threads")).executes(FoliageCommands::threads));
        root.then(literal("memory").requires(permission("memory")).executes(FoliageCommands::memory));
        root.then(literal("profiler").requires(permission("profiler"))
            .executes(context -> profiler(context, "profiler info"))
            .then(argument("arguments", StringArgumentType.greedyString())
                .executes(context -> profiler(context, "profiler " + StringArgumentType.getString(context, "arguments")))));
        root.then(literal("diagnostics").requires(permission("diagnostics")).executes(FoliageCommands::diagnostics));
        dispatcher.register(root);
    }

    public static Predicate<CommandSourceStack> permission(final String subcommand) {
        final String node = "foliagemc.command." + subcommand;
        return source -> source.hasPermission(Permissions.COMMANDS_ADMIN, node);
    }

    private static int help(final CommandContext<CommandSourceStack> context) {
        send(context, header("FoliageMC commands"));
        for (final String name : SUBCOMMANDS) {
            if (permission(name).test(context.getSource())) {
                send(context, line("/" + ROOT + " " + name));
            }
        }
        return 1;
    }

    private static int version(final CommandContext<CommandSourceStack> context) {
        final ServerBuildInfo info = ServerBuildInfo.buildInfo();
        send(context, header(info.brandName() + " " + info.asString(ServerBuildInfo.StringRepresentation.VERSION_SIMPLE)));
        send(context, line("Minecraft " + info.minecraftVersionName() + ", brand " + info.brandId().asString()));
        send(context, line("Git " + info.gitBranch().orElse("unknown branch") + "@" + info.gitCommit().orElse("unknown commit")));
        send(context, line("Upstreams: Canvas, Folia, Paper"));
        return 1;
    }

    private static int reload(final CommandContext<CommandSourceStack> context) {
        final FoliageSettings settings = FoliageConfig.reload();
        send(context, header("FoliageMC configuration reloaded"));
        if (settings.problems().isEmpty()) {
            send(context, line("No problems found"));
        }
        for (final String problem : settings.problems()) {
            send(context, Component.text(" - " + problem, NamedTextColor.YELLOW));
        }
        return settings.problems().isEmpty() ? 1 : 0;
    }

    private static int status(final CommandContext<CommandSourceStack> context) {
        final List<RegionMetrics> regions = MetricsCollector.collectRegions();
        final MinecraftServer server = MinecraftServer.getServer();
        int players = 0;
        int entities = 0;
        int chunks = 0;
        for (final RegionMetrics region : regions) {
            players += region.players();
            entities += region.entities();
            chunks += region.chunks();
        }
        send(context, header("FoliageMC status (window " + FoliageConfig.get(FoliageConfig.METRICS_WINDOW) + ")"));
        send(context, line("Worlds " + countLevels(server) + ", regions " + regions.size() + ", chunks " + chunks + ", entities " + entities + ", players " + players));
        send(context, line("Tick threads " + TickRegions.getScheduler().getTotalThreadCount() + " (" + TickRegions.getScheduler().schedulerRegistry.getEntry() + ")"));
        send(context, line("Global tick: " + format(MetricsCollector.globalTickTimes())));
        if (!regions.isEmpty()) {
            final RegionMetrics busiest = regions.getFirst();
            send(context, line("Busiest region #" + busiest.regionId() + " in " + busiest.worldName() + ": " + format(busiest.tickTimes())
                + ", ewma " + decimal(busiest.ewmaMillis()) + " ms, util " + percent(busiest.utilisation())));
        }
        send(context, line("Features: " + FoliageMC.featureSummary()));
        return 1;
    }

    private static int regions(final CommandContext<CommandSourceStack> context, final int limit) {
        final List<RegionMetrics> regions = MetricsCollector.collectRegions();
        send(context, header("Regions by utilisation (" + regions.size() + " total, window " + FoliageConfig.get(FoliageConfig.METRICS_WINDOW) + ")"));
        for (int index = 0; index < Math.min(limit, regions.size()); index++) {
            final RegionMetrics region = regions.get(index);
            send(context, line("#" + region.regionId() + " " + region.worldName() + " chunk " + region.centerChunkX() + "," + region.centerChunkZ()
                + " | " + format(region.tickTimes()) + " | ewma " + decimal(region.ewmaMillis()) + " ms | util " + percent(region.utilisation())
                + " | tps " + decimal(region.tps()) + " | over budget " + region.overBudgetTicks() + " | chunks " + region.chunks() + " entities " + region.entities() + " players " + region.players()));
        }
        return regions.size();
    }

    private static int chunksHere(final CommandContext<CommandSourceStack> context) {
        final @Nullable Entity entity = context.getSource().getEntity();
        if (entity == null) {
            send(context, Component.text("Run as a player or use /foliagemc chunks <world> <chunkX> <chunkZ>", NamedTextColor.RED));
            return 0;
        }
        return chunkReport(context, (ServerLevel) entity.level(), entity.chunkPosition().x(), entity.chunkPosition().z());
    }

    private static int chunksAt(final CommandContext<CommandSourceStack> context) {
        final String worldName = StringArgumentType.getString(context, "world");
        final @Nullable ServerLevel level = findLevel(worldName);
        if (level == null) {
            send(context, Component.text("Unknown world " + worldName, NamedTextColor.RED));
            return 0;
        }
        return chunkReport(context, level, IntegerArgumentType.getInteger(context, "chunkX"), IntegerArgumentType.getInteger(context, "chunkZ"));
    }

    private static int chunkReport(final CommandContext<CommandSourceStack> context, final ServerLevel level, final int chunkX, final int chunkZ) {
        final CommandSourceStack source = context.getSource();
        RegionizedServer.getInstance().taskQueue.queueTickTaskQueue(level, chunkX, chunkZ, () -> {
            final @Nullable LevelChunk chunk = level.getChunkIfLoaded(chunkX, chunkZ);
            if (chunk == null) {
                source.getBukkitSender().sendMessage(Component.text("Chunk " + chunkX + "," + chunkZ + " is not loaded", NamedTextColor.RED));
                return;
            }
            final int minX = chunkX << 4;
            final int minZ = chunkZ << 4;
            final AABB bounds = new AABB(minX, level.getMinY(), minZ, minX + 16, level.getMaxY() + 1, minZ + 16);
            final List<Entity> entities = level.getEntities((Entity) null, bounds, candidate -> true);
            final Map<String, Integer> byType = new TreeMap<>();
            for (final Entity candidate : entities) {
                byType.merge(candidate.getType().toShortString(), 1, Integer::sum);
            }
            source.getBukkitSender().sendMessage(header("Chunk " + chunkX + "," + chunkZ + " in " + level.getWorld().getName()));
            source.getBukkitSender().sendMessage(line("Entities " + entities.size() + ", block entities " + chunk.getBlockEntities().size()));
            if (!byType.isEmpty()) {
                source.getBukkitSender().sendMessage(line("By type: " + byType));
            }
        });
        return 1;
    }

    private static int lanes(final CommandContext<CommandSourceStack> context) {
        send(context, header("Chunk lanes"));
        send(context, line(FoliageMC.lanesSummary()));
        return 1;
    }

    private static int scheduler(final CommandContext<CommandSourceStack> context) {
        send(context, header("Region scheduler"));
        send(context, line("Implementation " + TickRegions.getScheduler().schedulerRegistry.getEntry()
            + ", alive tick threads " + TickRegions.getScheduler().getTotalThreadCount()
            + ", region profiling " + (TickRegions.getScheduler().supportsRegionProfiling() ? "supported" : "unsupported")));
        send(context, line("Plugin scheduler routing: " + FoliageMC.schedulerSummary()));
        return 1;
    }

    private static int threads(final CommandContext<CommandSourceStack> context) {
        final ThreadMXBean threadBean = ManagementFactory.getThreadMXBean();
        final Map<String, long[]> groups = new TreeMap<>();
        for (final ThreadInfo info : threadBean.dumpAllThreads(false, false)) {
            if (info == null) {
                continue;
            }
            final long[] group = groups.computeIfAbsent(threadGroupName(info.getThreadName()), key -> new long[2]);
            group[0]++;
            final long cpu = threadBean.isThreadCpuTimeSupported() ? threadBean.getThreadCpuTime(info.getThreadId()) : -1L;
            if (cpu > 0L) {
                group[1] += cpu;
            }
        }
        send(context, header("Threads (" + threadBean.getThreadCount() + " live, " + Runtime.getRuntime().availableProcessors() + " processors)"));
        for (final Map.Entry<String, long[]> group : groups.entrySet()) {
            send(context, line(group.getKey() + ": " + group.getValue()[0] + " thread(s), cpu " + decimal(group.getValue()[1] / 1.0E9) + " s"));
        }
        return 1;
    }

    private static int memory(final CommandContext<CommandSourceStack> context) {
        final MemoryUsage heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        send(context, header("Memory"));
        send(context, line("Heap used " + mebibytes(heap.getUsed()) + ", committed " + mebibytes(heap.getCommitted()) + ", max " + mebibytes(heap.getMax())));
        if (ManagementFactory.getThreadMXBean() instanceof com.sun.management.ThreadMXBean extended && extended.isThreadAllocatedMemorySupported()) {
            send(context, line("Allocated since start (all threads) " + mebibytes(extended.getTotalThreadAllocatedBytes())));
        }
        for (final GarbageCollectorMXBean collector : ManagementFactory.getGarbageCollectorMXBeans()) {
            send(context, line(collector.getName() + ": " + collector.getCollectionCount() + " collections, " + collector.getCollectionTime() + " ms total"));
        }
        return 1;
    }

    private static int profiler(final CommandContext<CommandSourceStack> context, final String sparkArguments) {
        final MinecraftServer server = MinecraftServer.getServer();
        server.getCommands().performPrefixedCommand(context.getSource(), "spark " + sparkArguments);
        return 1;
    }

    private static int diagnostics(final CommandContext<CommandSourceStack> context) {
        final FoliageSettings settings = FoliageConfig.settings();
        send(context, header("Diagnostics"));
        send(context, line("Configuration problems from last load: " + settings.problems().size()));
        for (final String problem : settings.problems()) {
            send(context, Component.text(" - " + problem, NamedTextColor.YELLOW));
        }
        for (final String entry : FoliageMC.diagnosticsSummary()) {
            send(context, line(entry));
        }
        return 1;
    }

    private static int countLevels(final MinecraftServer server) {
        int count = 0;
        for (final ServerLevel ignored : server.getAllLevels()) {
            count++;
        }
        return count;
    }

    private static @Nullable ServerLevel findLevel(final String name) {
        final MinecraftServer server = MinecraftServer.getServer();
        for (final ServerLevel level : server.getAllLevels()) {
            if (level.getWorld().getName().equals(name)) {
                return level;
            }
        }
        final @Nullable Identifier identifier = Identifier.tryParse(name);
        return identifier == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, identifier));
    }

    private static String threadGroupName(final String threadName) {
        final int hash = threadName.lastIndexOf('#');
        final String trimmed = hash > 0 ? threadName.substring(0, hash).trim() : threadName.replaceAll("[-\\s]?\\d+$", "");
        return trimmed.isEmpty() ? threadName : trimmed;
    }

    private static String format(final TickTimeSummary summary) {
        if (summary.samples() == 0) {
            return "no samples";
        }
        return "mspt mean " + decimal(summary.meanMillis()) + " p50 " + decimal(summary.p50Millis()) + " p95 " + decimal(summary.p95Millis())
            + " p99 " + decimal(summary.p99Millis()) + " max " + decimal(summary.maxMillis()) + " (" + summary.samples() + " ticks)";
    }

    private static String decimal(final double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static String percent(final double fraction) {
        return String.format(Locale.ROOT, "%.1f%%", fraction * 100.0);
    }

    private static String mebibytes(final long bytes) {
        return bytes < 0L ? "undefined" : String.format(Locale.ROOT, "%.1f MiB", bytes / 1048576.0);
    }

    private static Component header(final String text) {
        return Component.text(text, NamedTextColor.GREEN);
    }

    private static Component line(final String text) {
        return Component.text(" " + text, NamedTextColor.GRAY);
    }

    private static void send(final CommandContext<CommandSourceStack> context, final Component component) {
        context.getSource().getBukkitSender().sendMessage(component);
    }
}
