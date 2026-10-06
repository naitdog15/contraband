// W2 (DESIGN2 s3.3.1): per-galleon vertical links vanilla pathing cannot go UP (ladder shafts, 1x1 deck hatches).
package com.temog.contraband.content.plunderer.nav;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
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
 * Scans a ship's world-space box (so rotation does not matter) for climb connectors, cached per ship. Loaded chunks
 * only (never force-loads; a partial scan is retried sooner). Main thread only; the scan runs lazily on first request.
 */
public final class ShipConnectors {
    private ShipConnectors() {}

    public enum Kind { LADDER, HATCH }

    /**
     * {@code entry} = feet cell at the bottom, {@code exit} = default feet cell on the upper deck, {@code exits} = EVERY
     * standable cell beside the shaft top ({@code exit} is the first; {@link #exitToward} picks the one nearest the
     * destination), {@code column} = the climb shaft's x/z (y = entry y), {@code topFeetY} = the feet Y at which the
     * climb is finished, {@code runBottomY} = lowest climbable cell of a LADDER run (the entry itself for a HATCH).
     */
    public record Connector(Kind kind, BlockPos entry, BlockPos exit, BlockPos column, int topFeetY, int runBottomY,
                            List<BlockPos> exits) {
        public BlockPos exitToward(BlockPos dest) {
            BlockPos best = this.exit;
            double bestSq = Double.MAX_VALUE;
            for (BlockPos e : this.exits) {
                double dx = e.getX() - dest.getX(), dz = e.getZ() - dest.getZ();
                double sq = dx * dx + dz * dz;
                if (sq < bestSq) { bestSq = sq; best = e; }
            }
            return best;
        }
    }

    private static final int TTL = 6000;
    private static final int TTL_PARTIAL = 200;   // some chunk in the box was not loaded
    private static final int MAX_LADDER_RISE = 24;
    private static final int MAX_HATCH_RISE = 5;
    private static final int MAX_HATCH_DROP_SCAN = 5;
    private static final int PRUNE_SIZE = 64;       // past this many cached ships, entries older than TTL are dropped
    private static final Direction[] HORIZONTAL = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    private static final Map<ServerLevel, Long2ObjectOpenHashMap<Entry>> CACHE = new WeakHashMap<>();

    private record Entry(List<Connector> connectors, long scannedAt, boolean partial) {}

    public static List<Connector> get(ServerLevel level, StructureStart ship) {
        long now = level.getGameTime();
        Long2ObjectOpenHashMap<Entry> perLevel = CACHE.computeIfAbsent(level, l -> new Long2ObjectOpenHashMap<>());
        long key = ship.getChunkPos().toLong();
        Entry e = perLevel.get(key);
        if (e == null || now - e.scannedAt() > (e.partial() ? TTL_PARTIAL : TTL)) {
            e = scan(level, ship.getBoundingBox(), now);
            if (perLevel.size() >= PRUNE_SIZE) perLevel.values().removeIf(old -> now - old.scannedAt() > TTL);   // unloaded ships
            perLevel.put(key, e);
        }
        return e.connectors();
    }

    private static Entry scan(ServerLevel level, BoundingBox box, long now) {
        Cells cells = new Cells(level);
        List<Connector> out = new ArrayList<>();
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
                                    Connector c = ladder(cells, p.immutable());
                                    if (c != null) out.add(c);
                                }
                            } else if (cells.passable(p) && isHatch(cells, p)) {
                                Connector c = hatch(cells, p.immutable());
                                if (c != null) out.add(c);
                            }
                        }
                    }
                }
            }
        }
        return new Entry(Collections.unmodifiableList(out), now, partial);
    }

    /** {@code b} is the bottom cell of a climbable run. */
    @Nullable
    private static Connector ladder(Cells cells, BlockPos b) {
        BlockPos t = b;
        while (cells.climbable(t.above()) && t.getY() - b.getY() < MAX_LADDER_RISE + 2) t = t.above();
        if (t.getY() == b.getY()) return null;   // a single rope/ladder cell is not a climb run
        int topFeetY = t.getY() + 1;
        BlockPos entry = null;
        if (cells.support(b.below())) {
            entry = b;
        } else {
            // A ladder hanging 1-2 cells above a floor; otherwise rigging rope over nothing: skip.
            for (int k = 1; k <= 2 && entry == null; k++) {
                BlockPos c = b.below(k);
                if (cells.passable(c) && cells.support(c.below())) entry = c;
            }
        }
        if (entry == null) return null;
        int rise = topFeetY - entry.getY();
        if (rise < 2 || rise > MAX_LADDER_RISE) return null;
        // NEVER t.above() itself: the cell over a shaft has no floor for a 0.6-wide box, a mob "arriving" there falls.
        List<BlockPos> exits = standableNeighbours(cells, t.above());
        if (exits.isEmpty()) return null;
        return new Connector(Kind.LADDER, entry, exits.get(0), new BlockPos(b.getX(), entry.getY(), b.getZ()), topFeetY,
                b.getY(), exits);
    }

    /**
     * A passable, non-climbable cell with two passable cells above and 3+ real wall neighbours (loaded, collision, no
     * fluid, no fence/door/ladder): a floor hole. Water, fences, doors and unloaded cells are NOT walls.
     */
    private static boolean isHatch(Cells cells, BlockPos h) {
        int open = 0;
        for (Direction d : HORIZONTAL) {
            if (!cells.wall(h.relative(d)) && ++open > 1) return false;   // most air cells exit here
        }
        return cells.passable(h.above()) && cells.passable(h.above(2));
    }

    @Nullable
    private static Connector hatch(Cells cells, BlockPos h) {
        BlockPos f = h.below();
        int n = 0;
        while (cells.passable(f) && n < MAX_HATCH_DROP_SCAN) { f = f.below(); n++; }
        if (cells.passable(f)) return null;          // nothing within reach below
        BlockPos entry = f.above();
        if (!cells.standable(entry)) return null;    // e.g. a hole over water (water is not support)
        int topFeetY = h.getY() + 1;
        int rise = topFeetY - entry.getY();
        if (rise < 2 || rise > MAX_HATCH_RISE) return null;
        List<BlockPos> exits = standableNeighbours(cells, h.above());
        if (exits.isEmpty()) return null;
        return new Connector(Kind.HATCH, entry, exits.get(0), new BlockPos(h.getX(), entry.getY(), h.getZ()), topFeetY,
                entry.getY(), exits);
    }

    private static List<BlockPos> standableNeighbours(Cells cells, BlockPos top) {
        List<BlockPos> out = new ArrayList<>(4);
        for (Direction d : HORIZONTAL) {
            BlockPos n = top.relative(d);
            if (cells.standable(n)) out.add(n);
        }
        return Collections.unmodifiableList(out);
    }

    /**
     * ShipRouteGoal's pre-climb re-check (the cache can be up to 6000 ticks old). LADDER: the climbable run is still
     * present and continuous from its bottom to the top, with passable cells under it (a lifted entry) and head room
     * over it, so broken ladders never turn the shaft into an open-air elevator. HATCH: the shaft is still open
     * ({@code climbable || passable}) up to head room over the top. Either way the chosen exit must still be standable.
     */
    public static boolean isStillOpen(ServerLevel level, Connector c, BlockPos exit) {
        Cells cells = new Cells(level);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        boolean ladder = c.kind() == Kind.LADDER;
        for (int y = c.entry().getY(); y <= c.topFeetY() + 1; y++) {
            p.set(c.column().getX(), y, c.column().getZ());
            boolean ok;
            if (!ladder) ok = cells.climbable(p) || cells.passable(p);
            else if (y >= c.runBottomY() && y < c.topFeetY()) ok = cells.climbable(p);
            else ok = cells.passable(p);
            if (!ok) return false;
        }
        return cells.standable(exit);
    }

    // ---- Cell predicates. Unloaded cells are never passable, climbable or support, so nothing is ever built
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

        /** Empty collision shape (empty context) and no fluid. Ladders and ropes are NOT passable (plate/post). */
        boolean passable(BlockPos p) {
            BlockState st = this.state(p);
            return st != null && st.getFluidState().isEmpty() && st.getCollisionShape(this.level, p).isEmpty();
        }

        boolean climbable(BlockPos p) {
            BlockState st = this.state(p);
            return st != null && st.is(BlockTags.CLIMBABLE);
        }

        /** A real wall: loaded, collision, no fluid; not a fence/gate/door/ladder (those are not "closed" sides). */
        boolean wall(BlockPos p) {
            BlockState st = this.state(p);
            return st != null && st.getFluidState().isEmpty() && !st.is(BlockTags.CLIMBABLE)
                    && !st.is(BlockTags.FENCES) && !st.is(BlockTags.FENCE_GATES) && !st.is(BlockTags.WALLS)
                    && !st.is(BlockTags.DOORS) && !st.getCollisionShape(this.level, p).isEmpty();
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
