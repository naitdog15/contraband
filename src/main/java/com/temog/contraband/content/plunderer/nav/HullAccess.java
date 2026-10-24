// v3 boats lane: per-galleon boat access points (boarding ropes down to the water, rail gaps over open water).
// World-space scan of the ship box, so rotation does not matter. Separate from ShipConnectors on purpose: that one only
// models climbs whose exit is above the run, and treats ropes as solid for walking.
package com.temog.contraband.content.plunderer.nav;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Scans a ship's world-space box for boarding ropes and rail gaps, cached per ship. Loaded chunks only (never
 * force-loads; a partial scan is retried sooner). Main thread only; the scan runs lazily on first request.
 */
public final class HullAccess {
    private HullAccess() {}

    /**
     * {@code column} = the rope's x/z at {@code bottomY}; {@code waterY} = the surface water Y beside the rope;
     * {@code exit} = the deck feet cell to step onto at the top; {@code berth} = the outboard water cell (at waterY, air
     * above) where a boat stops.
     */
    public record Rope(BlockPos column, int bottomY, int topY, int waterY, BlockPos exit, BlockPos berth) {
        public double centreX() { return this.column.getX() + 0.5D; }
        public double centreZ() { return this.column.getZ() + 0.5D; }
    }

    /** {@code stand} = deck feet cell at the rail gap; {@code out} = direction to hop; {@code landing} = water cell (air above) below the gap. */
    public record Overboard(BlockPos stand, Direction out, BlockPos landing) {}

    private static final int TTL = 6000;
    private static final int TTL_PARTIAL = 200;   // some chunk in the box was not loaded
    private static final int PRUNE_SIZE = 64;     // past this many cached ships, entries older than TTL are dropped
    private static final int MAX_RUN = 24;        // longest rope run followed upward
    private static final int MIN_RISE = 3;        // the exit feet are at least this far above the water
    private static final int MAX_DROP = 8;        // deepest overboard fall that still counts
    private static final int MIN_DROP = 2;        // shallowest: a step down to the water is not a rail jump
    private static final Direction[] HORIZONTAL = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    private static final Map<ServerLevel, Long2ObjectOpenHashMap<Entry>> CACHE = new WeakHashMap<>();

    private record Entry(List<Rope> ropes, List<Overboard> overboard, long scannedAt, boolean partial) {}

    /** Boarding ropes of this ship (scan order). */
    public static List<Rope> ropes(ServerLevel level, StructureStart ship) {
        return entry(level, ship).ropes();
    }

    /** Rail gaps over open water on this ship's main deck. */
    public static List<Overboard> overboardSpots(ServerLevel level, StructureStart ship) {
        return entry(level, ship).overboard();
    }

    /** Drops the cache entry for this ship so the next request rescans (a rope was found unusable). */
    public static void invalidate(ServerLevel level, StructureStart ship) {
        Long2ObjectOpenHashMap<Entry> perLevel = CACHE.get(level);
        if (perLevel != null) perLevel.remove(ship.getChunkPos().toLong());
    }

    private static Entry entry(ServerLevel level, StructureStart ship) {
        long now = level.getGameTime();
        Long2ObjectOpenHashMap<Entry> perLevel = CACHE.computeIfAbsent(level, l -> new Long2ObjectOpenHashMap<>());
        long key = ship.getChunkPos().toLong();
        Entry e = perLevel.get(key);
        if (e == null || now - e.scannedAt() > (e.partial() ? TTL_PARTIAL : TTL)) {
            e = scan(level, ship.getBoundingBox(), now);
            if (perLevel.size() >= PRUNE_SIZE) perLevel.values().removeIf(old -> now - old.scannedAt() > TTL);   // unloaded ships
            perLevel.put(key, e);
        }
        return e;
    }

    private static Entry scan(ServerLevel level, BoundingBox box, long now) {
        Cells cells = new Cells(level);
        List<Rope> ropes = new ArrayList<>();
        List<Overboard> overboard = new ArrayList<>();
        LongOpenHashSet seenStands = new LongOpenHashSet();
        boolean partial = false;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int minY = Math.max(box.minY(), level.getMinBuildHeight());
        int maxY = Math.min(box.maxY(), level.getMaxBuildHeight() - 1);
        for (int cx = SectionPos.blockToSectionCoord(box.minX()); cx <= SectionPos.blockToSectionCoord(box.maxX()); cx++) {
            for (int cz = SectionPos.blockToSectionCoord(box.minZ()); cz <= SectionPos.blockToSectionCoord(box.maxZ()); cz++) {
                if (!level.hasChunk(cx, cz)) { partial = true; continue; }   // never force-load
                int x0 = Math.max(box.minX(), cx << 4), x1 = Math.min(box.maxX(), (cx << 4) + 15);
                int z0 = Math.max(box.minZ(), cz << 4), z1 = Math.min(box.maxZ(), (cz << 4) + 15);
                for (int x = x0; x <= x1; x++) {
                    for (int z = z0; z <= z1; z++) {
                        for (int y = minY; y <= maxY; y++) {
                            p.set(x, y, z);
                            BlockState st = cells.state(p);
                            if (st == null) continue;
                            if (st.is(BlockTags.CLIMBABLE)) {
                                if (!cells.climbable(p.below())) {
                                    Rope r = ropeAt(cells, box, p.immutable());
                                    if (r != null) ropes.add(r);
                                }
                            } else if (cells.standable(p)) {
                                BlockPos stand = p.immutable();
                                for (Direction d : HORIZONTAL) {
                                    BlockPos landing = overboardLanding(cells, stand, d);
                                    if (landing == null) continue;
                                    if (seenStands.add(stand.asLong())) overboard.add(new Overboard(stand, d, landing));
                                    break;   // one direction per stand cell
                                }
                            }
                        }
                    }
                }
            }
        }
        return new Entry(Collections.unmodifiableList(ropes), Collections.unmodifiableList(overboard), now, partial);
    }

    /** {@code bottom} is the bottom cell of a climbable run; null when it is not a boarding rope. */
    @Nullable
    private static Rope ropeAt(Cells cells, BoundingBox box, BlockPos bottom) {
        int x = bottom.getX(), z = bottom.getZ();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int topY = bottom.getY();
        while (topY - bottom.getY() < MAX_RUN && cells.climbable(m.set(x, topY + 1, z))) topY++;

        // The water surface beside the rope foot: the highest y with water outboard and air over it.
        int waterY = Integer.MIN_VALUE;
        for (int y = bottom.getY() + 1; y >= bottom.getY() - 1 && waterY == Integer.MIN_VALUE; y--) {
            for (Direction d : HORIZONTAL) {
                BlockPos n = new BlockPos(x + d.getStepX(), y, z + d.getStepZ());
                if (cells.water(n) && cells.passable(n.above())) { waterY = y; break; }
            }
        }
        if (waterY == Integer.MIN_VALUE) return null;

        // The exit: a standable deck cell beside the column, highest first, with the column itself open at body height.
        BlockPos exit = null;
        Direction exitDir = null;
        for (int fy = topY + 1; fy >= waterY + MIN_RISE && exit == null; fy--) {
            if (!cells.bodyClear(m.set(x, fy, z)) || !cells.bodyClear(m.set(x, fy + 1, z))) continue;
            for (Direction d : HORIZONTAL) {
                BlockPos e = new BlockPos(x + d.getStepX(), fy, z + d.getStepZ());
                if (box.isInside(e) && cells.standable(e)) { exit = e; exitDir = d; break; }
            }
        }
        if (exit == null) return null;

        // The berth: outboard water at the foot, opposite the exit first, then either side.
        Direction[] order = {exitDir.getOpposite(), exitDir.getClockWise(), exitDir.getCounterClockWise()};
        BlockPos berth = null;
        for (Direction d : order) {
            BlockPos n = new BlockPos(x + d.getStepX(), waterY, z + d.getStepZ());
            if (cells.openWater(n) && cells.passable(n.above())) { berth = n; break; }
        }
        if (berth == null) return null;
        return new Rope(new BlockPos(x, bottom.getY(), z), bottom.getY(), topY, waterY, exit, berth);
    }

    /** The water cell a hop from {@code s} towards {@code d} lands in, or null when the spot is not a usable rail gap. */
    @Nullable
    private static BlockPos overboardLanding(Cells cells, BlockPos s, Direction d) {
        BlockPos n = s.relative(d);
        // the 0.42 hop lifts the head about a block higher than walking
        if (!cells.passable(n) || !cells.passable(n.above()) || !cells.passable(n.above(2)) || !cells.passable(s.above(2))) return null;
        BlockPos landing = null;
        for (int k = 1; k <= MAX_DROP; k++) {
            BlockPos c = n.below(k);
            if (cells.water(c)) { landing = c; break; }
            if (!cells.passable(c)) return null;
        }
        if (landing == null || s.getY() - landing.getY() < MIN_DROP) return null;
        if (!cells.water(landing.relative(d))) return null;   // open water outward, not a 1x1 hole
        return landing;
    }

    /**
     * RopeBoardingGoal's pre-climb re-check (the cache can be up to 6000 ticks old): the rope run is still continuous up
     * to the exit, there is body room at the exit height, the exit is still standable and the berth is still water. A
     * wound-up pulley or a broken rope fails it.
     */
    public static boolean isRopeStillUsable(ServerLevel level, Rope rope) {
        Cells cells = new Cells(level);
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int x = rope.column().getX(), z = rope.column().getZ();
        for (int y = rope.bottomY(); y <= rope.exit().getY(); y++) {
            if (!cells.climbable(m.set(x, y, z))) return false;
        }
        if (!cells.bodyClear(m.set(x, rope.exit().getY(), z)) || !cells.bodyClear(m.set(x, rope.exit().getY() + 1, z))) return false;
        return cells.standable(rope.exit()) && cells.water(rope.berth());
    }

    /** LaunchBoatGoal's pre-walk re-check of one rail gap. */
    public static boolean isOverboardStillOpen(ServerLevel level, Overboard spot) {
        Cells cells = new Cells(level);
        return cells.standable(spot.stand()) && overboardLanding(cells, spot.stand(), spot.out()) != null;
    }

    // ---- Cell predicates. Unloaded cells are never passable, climbable, water or support, so nothing is ever built
    // across an unloaded chunk. ----

    /** Block reads through getChunkNow (never loads), with a one-chunk cache for the scan loop. */
    private static final class Cells {
        private final ServerLevel level;
        private long cachedChunk = Long.MIN_VALUE;
        @Nullable private LevelChunk chunk;

        Cells(ServerLevel level) { this.level = level; }

        @Nullable
        BlockState state(BlockPos p) {
            int cx = SectionPos.blockToSectionCoord(p.getX()), cz = SectionPos.blockToSectionCoord(p.getZ());
            long key = ((long) cx & 0xFFFFFFFFL) | (((long) cz & 0xFFFFFFFFL) << 32);   // ChunkPos.asLong layout
            if (key != this.cachedChunk) {
                this.cachedChunk = key;
                this.chunk = this.level.getChunkSource().getChunkNow(cx, cz);
            }
            return this.chunk == null ? null : this.chunk.getBlockState(p);
        }

        /** Empty collision shape (empty context) and no fluid. Ropes and ladders are NOT passable (plate/post). */
        boolean passable(BlockPos p) {
            BlockState st = this.state(p);
            return st != null && st.getFluidState().isEmpty() && st.getCollisionShape(this.level, p).isEmpty();
        }

        boolean climbable(BlockPos p) {
            BlockState st = this.state(p);
            return st != null && st.is(BlockTags.CLIMBABLE);
        }

        /** A living climber can occupy a vertical rope or ladder cell as well as an open one. */
        boolean bodyClear(BlockPos p) {
            return this.climbable(p) || this.passable(p);
        }

        boolean water(BlockPos p) {
            BlockState st = this.state(p);
            return st != null && st.getFluidState().is(FluidTags.WATER);
        }

        /** Water with an empty collision shape: a waterlogged stair or slab is water but not open for a hull. */
        boolean openWater(BlockPos p) {
            BlockState st = this.state(p);
            return st != null && st.getFluidState().is(FluidTags.WATER) && st.getCollisionShape(this.level, p).isEmpty();
        }

        /**
         * A floor: top at least half a block, covering at least half a block each way (so a vertical open trapdoor
         * or a post is not one), not climbable, not a fence/wall/gate (vanilla paths refuse them), no fluid.
         */
        boolean support(BlockPos p) {
            BlockState st = this.state(p);
            if (st == null || st.is(BlockTags.CLIMBABLE) || !st.getFluidState().isEmpty()) return false;
            if (st.is(BlockTags.FENCES) || st.is(BlockTags.FENCE_GATES) || st.is(BlockTags.WALLS)) return false;
            VoxelShape shape = st.getCollisionShape(this.level, p);
            if (shape.isEmpty()) return false;
            AABB b = shape.bounds();
            return b.maxY >= 0.5D && b.getXsize() >= 0.5D && b.getZsize() >= 0.5D;
        }

        boolean standable(BlockPos p) {
            return this.passable(p) && this.passable(p.above()) && this.support(p.below());
        }
    }
}
