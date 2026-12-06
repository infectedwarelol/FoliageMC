#!/usr/bin/env python3
import argparse
import collections
import datetime
import json
import re
import subprocess
import sys

MARKERS = {
    "entity.tick": "net.minecraft.server.level.ServerLevel.tickNonPassenger",
    "entity.move": "net.minecraft.world.entity.Entity.move",
    "entity.collide": "net.minecraft.world.entity.Entity.collide",
    "entity.checkInsideBlocks": "net.minecraft.world.entity.Entity.checkInsideBlocks",
    "entity.pushEntities": "net.minecraft.world.entity.LivingEntity.pushEntities",
    "entity.fluidInteraction": "net.minecraft.world.entity.EntityFluidInteraction.update",
    "entity.ai.goals": "net.minecraft.world.entity.ai.goal.GoalSelector.tick",
    "entity.ai.brain": "net.minecraft.world.entity.ai.Brain.tick",
    "entity.navigation": "net.minecraft.world.entity.ai.navigation.PathNavigation.tick",
    "entity.pathfinding": "net.minecraft.world.level.pathfinder.PathFinder.findPath",
    "collision.blocks": "ca.spottedleaf.moonrise.patches.collisions.CollisionUtil.getCollisionsForBlocksOrWorldBorder",
    "collision.entities": "ca.spottedleaf.moonrise.patches.collisions.CollisionUtil.getEntityHardCollisions",
    "level.getEntities": "net.minecraft.world.level.Level.getEntities",
    "tracking": "net.minecraft.server.level.ChunkMap.tick",
    "tracker.update": "net.minecraft.server.level.ChunkMap$TrackedEntity.updatePlayer",
    "entity.sendChanges": "net.minecraft.server.level.ServerEntity.sendChanges",
    "player.handleMove": "net.minecraft.server.network.ServerGamePacketListenerImpl.handleMovePlayer",
    "player.tick": "net.minecraft.server.level.ServerPlayer.tick",
    "player.doTick": "net.minecraft.server.level.ServerPlayer.doTick",
    "waypoints.updatePlayer": "io.canvasmc.canvas.threadedregions.world.waypoints.RegionizedWaypointManager.updatePlayer",
    "entity.scheduler": "io.papermc.paper.threadedregions.EntityScheduler.scheduleOrExecute",
    "network.flush": "net.minecraft.network.Connection.flushChannel",
    "blockEntities": "net.minecraft.world.level.Level.tickBlockEntities",
    "chunk.tick": "net.minecraft.server.level.ServerChunkCache.tickChunks",
    "level.tick": "net.minecraft.server.level.ServerLevel.tick",
    "region.tasks": "io.papermc.paper.threadedregions.TickRegionScheduler$RegionScheduleHandle.runTasks",
    "region.tick": "io.papermc.paper.threadedregions.TickRegionScheduler$RegionScheduleHandle.runTick",
}


def frame_name(frame):
    method = frame.get("method", {})
    type_name = method.get("type", {}).get("name", "?").replace("/", ".")
    return type_name + "." + method.get("name", "?")


def parse_time(value):
    return datetime.datetime.fromisoformat(value.replace("Z", "+00:00")).timestamp()


def load(jfr_bin, path, event, depth):
    output = subprocess.run(
        [jfr_bin, "print", "--json", "--stack-depth", str(depth), "--events", event, path],
        check=True, capture_output=True, text=True,
    ).stdout
    return json.loads(output)["recording"]["events"]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("recording")
    parser.add_argument("--jfr", default="jfr")
    parser.add_argument("--thread", default="Region Scheduler Thread")
    parser.add_argument("--start", type=float, default=0.0)
    parser.add_argument("--end", type=float, default=float("inf"))
    parser.add_argument("--top", type=int, default=25)
    parser.add_argument("--depth", type=int, default=96)
    args = parser.parse_args()
    thread_pattern = re.compile(args.thread)

    samples = 0
    self_counts = collections.Counter()
    inclusive = collections.Counter()
    for event in load(args.jfr, args.recording, "jdk.ExecutionSample", args.depth):
        values = event["values"]
        thread = values.get("sampledThread") or {}
        if not thread_pattern.search(thread.get("javaName") or thread.get("osName") or ""):
            continue
        timestamp = parse_time(values["startTime"])
        if not args.start <= timestamp <= args.end:
            continue
        frames = (values.get("stackTrace") or {}).get("frames") or []
        if not frames:
            continue
        samples += 1
        self_counts[frame_name(frames[0])] += 1
        names = {frame_name(frame) for frame in frames}
        for marker, method in MARKERS.items():
            if method in names:
                inclusive[marker] += 1

    allocation_total = 0
    allocation_sites = collections.Counter()
    for event in load(args.jfr, args.recording, "jdk.ObjectAllocationSample", 8):
        values = event["values"]
        thread = values.get("eventThread") or {}
        if not thread_pattern.search(thread.get("javaName") or thread.get("osName") or ""):
            continue
        timestamp = parse_time(values["startTime"])
        if not args.start <= timestamp <= args.end:
            continue
        frames = (values.get("stackTrace") or {}).get("frames") or []
        weight = int(values.get("weight") or 0)
        allocation_total += weight
        site = next((frame_name(frame) for frame in frames if not frame_name(frame).startswith(("java.", "jdk.", "it.unimi"))), frame_name(frames[0]) if frames else "?")
        allocation_sites[site] += weight

    duration = args.end - args.start if args.end != float("inf") else None
    result = {
        "threadFilter": args.thread,
        "cpuSamples": samples,
        "inclusivePercent": {k: round(100.0 * v / samples, 2) for k, v in inclusive.most_common()} if samples else {},
        "selfTop": [{"method": m, "percent": round(100.0 * c / samples, 2)} for m, c in self_counts.most_common(args.top)] if samples else [],
        "allocationSampledBytes": allocation_total,
        "allocationRateMiBPerSecond": round(allocation_total / duration / 1048576, 2) if duration else None,
        "allocationTop": [{"site": s, "percent": round(100.0 * w / allocation_total, 2)} for s, w in allocation_sites.most_common(args.top)] if allocation_total else [],
    }
    json.dump(result, sys.stdout, indent=2)
    sys.stdout.write("\n")


if __name__ == "__main__":
    main()
