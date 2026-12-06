package io.foliagemc.metrics;

public record RegionMetrics(
    String worldName,
    long regionId,
    int centerChunkX,
    int centerChunkZ,
    int chunks,
    int entities,
    int players,
    double tps,
    double utilisation,
    TickTimeSummary tickTimes,
    double ewmaMillis,
    double lastTickMillis,
    long overBudgetTicks
) {
}
