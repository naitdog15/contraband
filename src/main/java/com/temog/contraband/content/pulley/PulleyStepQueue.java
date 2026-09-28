// D2: replaces H's block-event post (H common/block/tiles/PulleyBlockTile.java:157-186) + PulleyCooperationData
// (H common/misc/block_movement/PulleyCooperationData.java) + CooperationTable (H .../CooperationTable.java) with a
// server-thread-only, same-tick queue. Moonlight 1.20 has no WorldSavedData equivalent, and a same-tick grouping
// needs no persistence (translation/D2.md s2, s3a). The mixin enqueues; the END listener drains once per level per
// tick.
package com.temog.contraband.content.pulley;

import com.temog.contraband.config.ContrabandConfig;
import net.mehvahdjukaar.supplementaries.common.block.tiles.PulleyBlockTile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class PulleyStepQueue {
    private PulleyStepQueue() {}

    private static final int COOPERATION_RADIUS_PER_AXIS = 12;   // H PulleyCooperationData.java:20
    private static final int MAX_GROUP = 64;                     // Contraband bound on packet/resolve size (head has none)

    // pos -> extending. Server thread only: the mixin enqueues from server-side rotateDirectly calls, the END
    // listener drains on the server thread. LinkedHashMap keeps first-come order for the cooperation scan.
    private static final Map<ResourceKey<Level>, LinkedHashMap<BlockPos, Boolean>> PENDING = new HashMap<>();
    private static boolean instantFallback;                      // read by the rotateIndirect injector, server thread only

    public static void enqueue(ServerLevel level, BlockPos pos, boolean extending) {
        PENDING.computeIfAbsent(level.dimension(), k -> new LinkedHashMap<>()).putIfAbsent(pos.immutable(), extending);
    }

    public static boolean isInstantFallbackRunning() {
        return instantFallback;
    }

    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        LinkedHashMap<BlockPos, Boolean> pending = PENDING.remove(level.dimension());   // snapshot: re-entrant enqueues go to next tick
        if (pending == null || pending.isEmpty()) return;
        Set<BlockPos> moved = new HashSet<>();
        for (Map.Entry<BlockPos, Boolean> e : pending.entrySet()) {
            if (!moved.contains(e.getKey())) runGroup(level, e.getKey(), e.getValue(), pending, moved);
        }
    }

    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) PENDING.remove(level.dimension());
    }

    private static void runGroup(ServerLevel level, BlockPos primaryPos, boolean extending,
                                  Map<BlockPos, Boolean> pending, Set<BlockPos> moved) {
        PulleyBlockTile primary = PulleyWinding.pulleyAt(level, primaryPos);
        if (primary == null) return;
        Block rope = PulleyWinding.woundOrHangingRope(primary);
        if (rope == null || PulleyWinding.isRopeColumnAnimating(level, primaryPos)
                || !PulleyWinding.canWind(primary, rope, extending)) return;

        List<BlockPos> group = new ArrayList<>();
        group.add(primaryPos);
        if (ContrabandConfig.ContinuousPulleys.COOPERATIVE.get()) {
            // H PulleyCooperationData.getCooperators :61-69 + PulleyBlockTile.addCooperatingRopeColumns :228-239.
            // Non-transitive (relative to the primary), first-come primary, same tick only (card fixes the head's
            // 20-tick joinable window at one tick).
            for (Map.Entry<BlockPos, Boolean> c : pending.entrySet()) {
                BlockPos pos = c.getKey();
                if (group.size() >= MAX_GROUP) break;
                if (pos.equals(primaryPos) || moved.contains(pos) || c.getValue() != extending || !withinReach(pos, primaryPos)) continue;
                PulleyBlockTile t = PulleyWinding.pulleyAt(level, pos);
                if (t == null || PulleyWinding.isRopeColumnAnimating(level, pos)
                        || PulleyWinding.woundOrHangingRope(t) != rope || !PulleyWinding.canWind(t, rope, extending)) continue;
                group.add(pos);
            }
        }

        int maxColumn = ContrabandConfig.ContinuousPulleys.MAX_COLUMN.get();
        for (BlockPos p : group) {
            if (PulleyWinding.ropeColumnLength(level, p, rope, maxColumn + 1) > maxColumn) {
                runInstant(level, group, extending);
                moved.addAll(group);
                return;
            }
        }

        int totalLimit = group.size() * ContrabandConfig.ContinuousPulleys.PULL_LIMIT.get();
        int ticks = ContrabandConfig.ContinuousPulleys.ANIMATION_TICKS.get();
        List<PulleyStructureResolver.RopeColumn> columns = new ArrayList<>();
        for (BlockPos p : group) columns.add(new PulleyStructureResolver.RopeColumn(p, rope, PulleyWinding.HANG, extending));
        PulleyStructureResolver resolver = new PulleyStructureResolver(level, columns, totalLimit);
        if (!resolver.resolve() || resolver.hasNothingToMove()) return;   // failed: cooperators stay eligible (head marks only on success, :220-224)

        for (BlockPos p : resolver.getPulleysWhoseColumnMoves()) {
            PulleyBlockTile t = PulleyWinding.pulleyAt(level, p);
            if (t != null) PulleyWinding.onRopeColumnStartedMoving(t, rope, extending);
        }
        ContinuousPulleyMover.moveOneStep(level, resolver, ticks);
        moved.addAll(group);
        PulleyStepPacket.sendToTrackers(level, new PulleyStepPacket(level.dimension(), List.copyOf(group),
                BuiltInRegistries.BLOCK.getKey(rope), extending, ticks, totalLimit));
    }

    private static void runInstant(ServerLevel level, List<BlockPos> group, boolean extending) {
        instantFallback = true;
        try {
            for (BlockPos p : group) {
                PulleyBlockTile t = PulleyWinding.pulleyAt(level, p);
                if (t == null) continue;
                if (extending) t.releaseRopeDown(); else t.pullRopeUp();     // src120 PulleyBlockTile.java:94-96,120-122
            }
        } finally {
            instantFallback = false;
        }
    }

    private static boolean withinReach(BlockPos a, BlockPos b) {             // H PulleyCooperationData.java:87-91
        return Math.abs(a.getX() - b.getX()) <= COOPERATION_RADIUS_PER_AXIS
                && Math.abs(a.getY() - b.getY()) <= COOPERATION_RADIUS_PER_AXIS
                && Math.abs(a.getZ() - b.getZ()) <= COOPERATION_RADIUS_PER_AXIS;
    }
}
