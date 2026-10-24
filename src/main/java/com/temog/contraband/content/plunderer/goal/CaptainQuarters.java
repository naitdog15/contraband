// New (plunderer v3, lord lane). Finds the galleon's captain's quarters (the room behind the gold door), caches its cells, and
// opens or closes the door for the Plunderlord. Server side, main thread only; nothing is ever force-loaded.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.Contraband;
import com.temog.contraband.content.galleon.GalleonShips;
import com.temog.contraband.content.galleon.GalleonStructure;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.weapon.ShadowStep;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.mehvahdjukaar.supplementaries.common.block.blocks.GoldDoorBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

public final class CaptainQuarters {
    private CaptainQuarters() {}

    // The fixed door cells (galleon.nbt: door (9,8,11), inside (9,8,10), outside (9,8,12), seed (9,8,8)) now come from the
    // ship profile, GalleonStructure.ShipProfile.GALLEON. A profile without door cells (the pirate ships) is scan-only.
    static final int MIN_CELLS = 8, MAX_CELLS = 96, MAX_DY = 3, ROOF_REACH = 4;
    static final int REBUILD_TICKS = 1200, RETRY_TICKS = 200;

    /** The quarters of one galleon. {@code cells} holds the feet cell of every walkable spot; {@code box} spans them. */
    public record Layout(BlockPos door, BlockPos inside, BlockPos outside, BlockPos anchor,
                         LongOpenHashSet cells, List<BlockPos> cellList, AABB box) {
        /** Tolerant to slab, stair and carpet floor heights: the cell itself, or the one above or below. */
        public boolean contains(BlockPos feet) {
            return this.cells.contains(feet.asLong()) || this.cells.contains(feet.above().asLong())
                    || this.cells.contains(feet.below().asLong());
        }

        public boolean contains(Entity e) {
            return this.contains(e.blockPosition());
        }
    }

    private static final class Entry {
        @Nullable Layout layout;
        long builtAt = Long.MIN_VALUE / 2;
    }

    // Same pattern as GalleonShips.INFOS: weak per level, keyed by the ship's StructureStart chunk.
    private static final Map<ServerLevel, Long2ObjectOpenHashMap<Entry>> CACHE = new WeakHashMap<>();

    /**
     * The cached layout of {@code ship}, rebuilt when due; null when the ship has no usable quarters or is not loaded.
     * Only ships in {@code #contraband:plunderlord_ships} have quarters.
     */
    @Nullable
    public static Layout of(ServerLevel level, @Nullable StructureStart ship, PlundererEntity probe) {
        if (ship == null) return null;
        Entry entry = CACHE.computeIfAbsent(level, l -> new Long2ObjectOpenHashMap<>())
                .computeIfAbsent(ship.getChunkPos().toLong(), k -> new Entry());
        long now = level.getGameTime();
        if (now - entry.builtAt <= (entry.layout == null ? RETRY_TICKS : REBUILD_TICKS)) return entry.layout;
        // A lordless ship (the sloop) has no ship_profile, so it would otherwise resolve to the galleon's door cells.
        if (!GalleonShips.hasPlunderlord(level, ship)) {
            entry.builtAt = now;
            return entry.layout = null;
        }
        if (!(ship.getPieces().get(0) instanceof PoolElementStructurePiece start)) {
            entry.builtAt = now;
            return entry.layout = null;
        }
        GalleonStructure.CaptainDoor fixed = GalleonShips.profile(ship).captainDoor().orElse(null);
        if (fixed != null) {
            BlockPos door = toWorld(start, fixed.door()), seed = toWorld(start, fixed.seed()), inside = toWorld(start, fixed.inside());
            if (!level.isLoaded(door) || !level.isLoaded(seed) || !level.isLoaded(inside)) return entry.layout;   // keep what we have
        } else if (!pieceLoaded(level, start.getBoundingBox())) {
            return entry.layout;   // scan-only: the door may be anywhere in the start piece, so wait until all of it is loaded
        }
        entry.builtAt = now;
        entry.layout = build(level, ship, start, probe, fixed);
        return entry.layout;
    }

    /** Every chunk under the box is loaded (FULL, in memory); never loads one. */
    private static boolean pieceLoaded(ServerLevel level, BoundingBox box) {
        for (int cx = SectionPos.blockToSectionCoord(box.minX()); cx <= SectionPos.blockToSectionCoord(box.maxX()); cx++) {
            for (int cz = SectionPos.blockToSectionCoord(box.minZ()); cz <= SectionPos.blockToSectionCoord(box.maxZ()); cz++) {
                if (!level.hasChunk(cx, cz)) return false;
            }
        }
        return true;
    }

    private static BlockPos toWorld(PoolElementStructurePiece start, BlockPos local) {
        // The start piece is placed with no rotation pivot (SinglePoolElement never sets one), so the pivot is the origin.
        return start.getPosition().offset(StructureTemplate.transform(local, Mirror.NONE, start.getRotation(), BlockPos.ZERO));
    }

    /** {@code fixed} = the profile's door cells (galleon), or null for a scan-only ship (pirate ships: no seed fallback). */
    @Nullable
    private static Layout build(ServerLevel level, StructureStart ship, PoolElementStructurePiece start, PlundererEntity probe,
                                @Nullable GalleonStructure.CaptainDoor fixed) {
        BlockPos door = null, inside = null, outside = null, seed = null;
        boolean scan = true;
        if (fixed != null) {
            door = toWorld(start, fixed.door());
            inside = toWorld(start, fixed.inside());
            outside = toWorld(start, fixed.outside());
            seed = toWorld(start, fixed.seed());
            BlockState ds = level.getBlockState(door);
            scan = !(ds.getBlock() instanceof DoorBlock) || ds.getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER;
        }
        if (scan) {
            // Template changed, or the door was broken, or the ship has no fixed door cells: look for a gold door lower
            // half in the start piece.
            BlockPos found = scanForGoldDoor(level, start.getBoundingBox());
            if (found != null) {
                Direction facing = level.getBlockState(found).getValue(DoorBlock.FACING);
                BlockPos a = found.relative(facing), b = found.relative(facing.getOpposite());
                // Inside is the roofed side; doors face away from the placer (see galleon.nbt: facing north, room to the south).
                boolean roofA = roofed(level, a), roofB = roofed(level, b);
                boolean aIsInside = roofA == roofB ? true : roofA;
                door = found;
                inside = aIsInside ? a : b;
                outside = aIsInside ? b : a;
            } else if (fixed == null) {
                Contraband.LOGGER.debug("Captain quarters: no gold door in ship {}", ship.getChunkPos());
                return null;
            }
        }
        BlockPos from = inside;
        if (ShadowStep.findStand(level, probe, inside.getX() + 0.5D, inside.getY(), inside.getZ() + 0.5D) == null) {
            if (seed == null) {
                Contraband.LOGGER.debug("Captain quarters: no stand inside the door of ship {}", ship.getChunkPos());
                return null;
            }
            from = seed;
        }
        Vec3 startFeet = ShadowStep.findStand(level, probe, from.getX() + 0.5D, from.getY(), from.getZ() + 0.5D);
        if (startFeet == null) {
            Contraband.LOGGER.debug("Captain quarters: no stand at the seed for ship {}", ship.getChunkPos());
            return null;
        }
        BoundingBox pieceBox = start.getBoundingBox();
        LongOpenHashSet seen = new LongOpenHashSet();
        List<BlockPos> cells = new ArrayList<>();
        List<Integer> depths = new ArrayList<>();
        ArrayDeque<Vec3> queue = new ArrayDeque<>();
        ArrayDeque<Integer> queueDepth = new ArrayDeque<>();
        BlockPos first = BlockPos.containing(startFeet);
        seen.add(first.asLong());
        cells.add(first);
        depths.add(0);
        queue.add(startFeet);
        queueDepth.add(0);
        int baseY = first.getY();
        while (!queue.isEmpty()) {
            Vec3 cur = queue.poll();
            int depth = queueDepth.poll();
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos np = BlockPos.containing(cur).relative(d);
                Vec3 f = ShadowStep.findStand(level, probe, np.getX() + 0.5D, cur.y, np.getZ() + 0.5D);
                if (f == null) continue;
                BlockPos cell = BlockPos.containing(f);
                if (!pieceBox.isInside(cell) || Math.abs(cell.getY() - baseY) > MAX_DY) continue;
                if (level.getBlockState(cell).getBlock() instanceof DoorBlock || level.getBlockState(cell.above()).getBlock() instanceof DoorBlock) continue;
                if (!roofed(level, cell)) continue;
                if (!seen.add(cell.asLong())) continue;
                cells.add(cell);
                depths.add(depth + 1);
                if (cells.size() > MAX_CELLS) {
                    Contraband.LOGGER.debug("Captain quarters of ship {} leaked (over {} cells)", ship.getChunkPos(), MAX_CELLS);
                    return null;
                }
                queue.add(f);
                queueDepth.add(depth + 1);
            }
        }
        if (cells.size() < MIN_CELLS) {
            Contraband.LOGGER.debug("Captain quarters of ship {} too small ({} cells)", ship.getChunkPos(), cells.size());
            return null;
        }
        // Anchor: deepest cell from the door (the back of the dais); ties go to the one farthest from the door.
        int best = 0;
        double bestDoorDist = -1.0D;
        int bestDepth = -1;
        for (int i = 0; i < cells.size(); i++) {
            double dd = cells.get(i).distSqr(door);
            if (depths.get(i) > bestDepth || (depths.get(i) == bestDepth && dd > bestDoorDist)) {
                best = i;
                bestDepth = depths.get(i);
                bestDoorDist = dd;
            }
        }
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        for (BlockPos c : cells) {
            minX = Math.min(minX, c.getX());
            minY = Math.min(minY, c.getY());
            minZ = Math.min(minZ, c.getZ());
            maxX = Math.max(maxX, c.getX() + 1.0D);
            maxY = Math.max(maxY, c.getY() + 2.0D);
            maxZ = Math.max(maxZ, c.getZ() + 1.0D);
        }
        return new Layout(door.immutable(), inside.immutable(), outside.immutable(), cells.get(best).immutable(), seen,
                List.copyOf(cells), new AABB(minX, minY, minZ, maxX, maxY, maxZ));
    }

    /** Some block with a collision shape in y+2..y+5 of the cell's column (the room has a ceiling; the open deck does not). */
    private static boolean roofed(Level level, BlockPos feetCell) {
        for (int dy = 2; dy <= 2 + ROOF_REACH - 1; dy++) {
            BlockPos p = feetCell.above(dy);
            if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty()) return true;
        }
        return false;
    }

    /** First gold door lower half in the box, loaded chunks only (section prefilter, like GalleonShips.scanBells). */
    @Nullable
    private static BlockPos scanForGoldDoor(ServerLevel level, BoundingBox box) {
        int minSy = Math.max(SectionPos.blockToSectionCoord(box.minY()), level.getMinSection());
        int maxSy = Math.min(SectionPos.blockToSectionCoord(box.maxY()), level.getMaxSection() - 1);
        for (int cx = SectionPos.blockToSectionCoord(box.minX()); cx <= SectionPos.blockToSectionCoord(box.maxX()); cx++) {
            for (int cz = SectionPos.blockToSectionCoord(box.minZ()); cz <= SectionPos.blockToSectionCoord(box.maxZ()); cz++) {
                if (!level.hasChunk(cx, cz)) continue;
                LevelChunk chunk = level.getChunk(cx, cz);
                for (int sy = minSy; sy <= maxSy; sy++) {
                    LevelChunkSection section = chunk.getSection(level.getSectionIndexFromSectionY(sy));
                    if (section.hasOnlyAir() || !section.maybeHas(s -> s.getBlock() instanceof GoldDoorBlock)) continue;
                    int x0 = Math.max(box.minX(), cx << 4), x1 = Math.min(box.maxX(), (cx << 4) + 15);
                    int y0 = Math.max(box.minY(), sy << 4), y1 = Math.min(box.maxY(), (sy << 4) + 15);
                    int z0 = Math.max(box.minZ(), cz << 4), z1 = Math.min(box.maxZ(), (cz << 4) + 15);
                    for (int y = y0; y <= y1; y++) {
                        for (int z = z0; z <= z1; z++) {
                            for (int x = x0; x <= x1; x++) {
                                BlockState s = section.getBlockState(x & 15, y & 15, z & 15);
                                if (s.getBlock() instanceof GoldDoorBlock && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) {
                                    return new BlockPos(x, y, z);
                                }
                            }
                        }
                    }
                }
            }
        }
        return null;
    }

    // ---- the door ----

    /** The quarters door is any DoorBlock lower half at {@code l.door()} (a gold door, or the dark oak one that replaces it). */
    public static boolean isDoorClosed(Level level, Layout l) {
        BlockState s = level.getBlockState(l.door());
        return s.getBlock() instanceof DoorBlock && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER && !s.getValue(DoorBlock.OPEN);
    }

    public static boolean isDoorBlock(Level level, Layout l) {
        BlockState s = level.getBlockState(l.door());
        return s.getBlock() instanceof DoorBlock && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER;
    }

    /** No-op when there is no door block there. The open state survives: GoldDoorBlock never resets OPEN from a neighbour update. */
    public static void setDoor(ServerLevel level, Layout l, @Nullable Entity who, boolean open) {
        BlockState s = level.getBlockState(l.door());
        if (s.getBlock() instanceof DoorBlock door && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER && s.getValue(DoorBlock.OPEN) != open) {
            door.setOpen(who, level, s, l.door(), open);
        }
    }

    /** True when nothing alive stands in the door frame, so closing cannot trap or squeeze anyone. */
    public static boolean doorClear(ServerLevel level, Layout l) {
        AABB frame = new AABB(l.door()).minmax(new AABB(l.door().above())).inflate(0.2D);
        return level.getEntitiesOfClass(LivingEntity.class, frame, LivingEntity::isAlive).isEmpty();
    }

    // ---- intruders ----

    /** An entity he would fight, standing in his quarters (players only if not creative or spectator, and iron golems). */
    public static boolean intruderInside(ServerLevel level, PlundererEntity c, Layout l) {
        return nearestIntruderInside(level, c, l) != null;
    }

    @Nullable
    public static LivingEntity nearestIntruderInside(ServerLevel level, PlundererEntity c, Layout l) {
        LivingEntity best = null;
        double bestSq = Double.MAX_VALUE;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, l.box(),
                e -> CaptainMind.isIntruder(c, e) && l.contains(e))) {
            double d = c.distanceToSqr(e);
            if (d < bestSq) {
                bestSq = d;
                best = e;
            }
        }
        return best;
    }

    // ---- the open deck (stand-off spot) ----

    /**
     * Open main-deck spot just outside the door (the stand-off), else any open deck stand; null when there is none.
     * The returned feet position passes {@link CaptainShipBounds#isValidStand}.
     */
    @Nullable
    public static Vec3 standOffSpot(PlundererEntity c, @Nullable Layout l, StructureStart ship) {
        if (l != null) {
            int dx = Integer.signum(l.outside().getX() - l.inside().getX());
            int dz = Integer.signum(l.outside().getZ() - l.inside().getZ());
            Direction out = Direction.fromDelta(dx, 0, dz);
            if (out != null && out.getAxis().isHorizontal()) {
                Direction side = out.getClockWise();
                int[] ks = {2, 3, 4, 5, 6};
                int[] lats = {0, 2, -2, 4, -4};
                for (int k : ks) {
                    for (int lat : lats) {
                        BlockPos p = l.outside().relative(out, k).relative(side, lat);
                        Vec3 s = CaptainShipBounds.findShipStand(c, p.getX() + 0.5D, l.outside().getY(), p.getZ() + 0.5D, ship);
                        if (s != null && !l.contains(BlockPos.containing(s)) && isOpenStand(c.level(), c, s)) return s;
                    }
                }
            }
        }
        return anyOpenDeckStand(c, ship);
    }

    /** No roof over the head, and at least 5 of the 8 surrounding columns walkable at about the same height. Sails lower sky light, so no canSeeSky. */
    public static boolean isOpenStand(Level level, PlundererEntity probe, Vec3 feet) {
        BlockPos base = BlockPos.containing(feet);
        for (int dy = 2; dy <= 5; dy++) {
            BlockPos p = base.above(dy);
            if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty()) return false;
        }
        int walkable = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                Vec3 n = ShadowStep.findStand(level, probe, feet.x + dx, feet.y, feet.z + dz);
                if (n != null && Math.abs(n.y - feet.y) <= 0.6D) walkable++;
            }
        }
        return walkable >= 5;
    }

    /** Sampler fallback: 24 hull samples at about main-deck height, the nearest open one. */
    @Nullable
    public static Vec3 anyOpenDeckStand(PlundererEntity c, StructureStart ship) {
        List<BoundingBox> hull = CaptainShipBounds.hullBoxes(ship);
        if (hull.isEmpty()) return null;
        int yHint = CaptainShipBounds.mainDeckY(ship);   // the profile's main deck (galleon: hull top - 7); findStand snaps
        Vec3 best = null;
        double bestSq = Double.MAX_VALUE;
        for (int i = 0; i < 24; i++) {
            BoundingBox b = hull.get(c.getRandom().nextInt(hull.size()));
            double x = b.minX() + c.getRandom().nextInt(b.getXSpan()) + 0.5D;
            double z = b.minZ() + c.getRandom().nextInt(b.getZSpan()) + 0.5D;
            Vec3 s = CaptainShipBounds.findShipStand(c, x, yHint, z, ship);
            if (s == null || !isOpenStand(c.level(), c, s)) continue;
            double d = c.distanceToSqr(s);
            if (d < bestSq) {
                bestSq = d;
                best = s;
            }
        }
        return best;
    }
}
