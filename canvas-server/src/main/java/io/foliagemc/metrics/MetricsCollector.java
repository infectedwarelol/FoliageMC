package io.foliagemc.metrics;

import ca.spottedleaf.common.time.TickData;
import io.foliagemc.config.FoliageConfig;
import io.papermc.paper.threadedregions.RegionizedServer;
import io.papermc.paper.threadedregions.ThreadedRegionizer;
import io.papermc.paper.threadedregions.TickRegionScheduler;
import io.papermc.paper.threadedregions.TickRegions;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import org.jspecify.annotations.Nullable;

public final class MetricsCollector {
    private MetricsCollector() {
    }

    public static List<RegionMetrics> collectRegions() {
        final MinecraftServer server = MinecraftServer.getServer();
        final List<RegionMetrics> result = new ArrayList<>();
        if (server == null) {
            return result;
        }
        final List<ThreadedRegionizer.ThreadedRegion<TickRegions.TickRegionData, TickRegions.TickRegionSectionData>> regions = new ArrayList<>();
        for (final ServerLevel level : server.getAllLevels()) {
            level.regioniser.computeForAllRegions(regions::add);
        }
        final long now = System.nanoTime();
        final String window = FoliageConfig.get(FoliageConfig.METRICS_WINDOW);
        for (final ThreadedRegionizer.ThreadedRegion<TickRegions.TickRegionData, TickRegions.TickRegionSectionData> region : regions) {
            final TickRegions.TickRegionData data = region.getData();
            final TickRegionScheduler.RegionScheduleHandle handle = data.getRegionSchedulingHandle();
            final TickData.@Nullable TickReportData report = report(handle, window, now);
            final @Nullable ChunkPos center = region.getCenterChunk();
            final TickRegions.RegionStats stats = data.getRegionStats();
            result.add(new RegionMetrics(
                region.regioniser.world.getWorld().getName(),
                region.getId(),
                center == null ? 0 : center.x(),
                center == null ? 0 : center.z(),
                stats.getChunkCount(),
                stats.getEntityCount(),
                stats.getPlayerCount(),
                report == null ? TickRegionScheduler.getTickRate() : report.tpsData().segmentAll().average(),
                report == null ? 0.0 : report.utilisation(),
                report == null ? TickTimeSummary.EMPTY : TickTimeSummary.of(report.timePerTickData().rawData()),
                handle.foliage$load.ewmaMillis(),
                handle.foliage$load.lastTickMillis(),
                handle.foliage$load.overBudgetTicks()
            ));
        }
        result.sort(Comparator.comparingDouble(RegionMetrics::utilisation).reversed());
        return result;
    }

    public static TickTimeSummary globalTickTimes() {
        final TickData.@Nullable TickReportData report = report(RegionizedServer.getGlobalTickData(), FoliageConfig.get(FoliageConfig.METRICS_WINDOW), System.nanoTime());
        return report == null ? TickTimeSummary.EMPTY : TickTimeSummary.of(report.timePerTickData().rawData());
    }

    private static TickData.@Nullable TickReportData report(final TickRegionScheduler.RegionScheduleHandle handle, final String window, final long now) {
        return switch (window) {
            case "5s" -> handle.getTickReport5s(now);
            case "15s" -> handle.getTickReport15s(now);
            case "5m" -> handle.getTickReport5m(now);
            case "15m" -> handle.getTickReport15m(now);
            default -> handle.getTickReport1m(now);
        };
    }
}
