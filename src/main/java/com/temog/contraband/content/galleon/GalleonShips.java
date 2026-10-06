package com.temog.contraband.content.galleon;

import com.temog.contraband.Contraband;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * W4 (DESIGN2 s6.2): "which galleon is this" lookups and the per-ship bell cache the ship alarm uses.
 * Only naturally generated galleons are found: vanilla /place structure records no StructureStart or references.
 * Everything is transient (no SavedData) and main-thread only; callers pass positions in loaded chunks.
 */
public final class GalleonShips {
    private GalleonShips() {}

    public static final ResourceKey<Structure> GALLEON_KEY = ResourceKey.create(Registries.STRUCTURE, Contraband.id("galleon"));

    private static final int RESCAN_TICKS = 6000;
    private static final int RESCAN_TICKS_INCOMPLETE = 600;   // no bell found yet, or some chunk was unloaded

    private static final Map<ServerLevel, Long2ObjectOpenHashMap<ShipInfo>> INFOS = new WeakHashMap<>();

    /** Galleon start with a PIECE containing pos (a block on the ship: bells), or null. */
    @Nullable
    public static StructureStart shipWithPieceAt(ServerLevel level, BlockPos pos) {
        StructureStart start = level.structureManager().getStructureWithPieceAt(pos, GALLEON_KEY);
        return start.isValid() ? start : null;
    }

    /** Galleon start whose overall bounding box contains pos (anything "on board", incl. water between pieces), or null. */
    @Nullable
    public static StructureStart shipAt(ServerLevel level, BlockPos pos) {
        Structure structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(GALLEON_KEY);
        if (structure == null) return null;   // datapack removed the galleon
        StructureStart start = level.structureManager().getStructureAt(pos, structure);
        return start.isValid() ? start : null;
    }

    /** Cached per ship; the same instance survives bell rescans, so the W5 alarm timestamps persist until unload. */
    public static ShipInfo info(ServerLevel level, StructureStart ship) {
        long key = ship.getChunkPos().toLong();
        return INFOS.computeIfAbsent(level, l -> new Long2ObjectOpenHashMap<>())
                .computeIfAbsent(key, k -> new ShipInfo(k, ship.getBoundingBox()));
    }

    /** Nearest still-present bell of this ship within maxDist of from, or null. */
    @Nullable
    public static BlockPos nearestBell(ServerLevel level, StructureStart ship, Vec3 from, double maxDist) {
        ShipInfo info = info(level, ship);
        long now = level.getGameTime();
        if (now - info.scannedAt > (info.bells.isEmpty() || info.partial ? RESCAN_TICKS_INCOMPLETE : RESCAN_TICKS)) {
            scanBells(level, info, now);
        }
        BlockPos best = null;
        double bestSq = maxDist * maxDist;
        for (Iterator<BlockPos> it = info.bells.iterator(); it.hasNext(); ) {
            BlockPos pos = it.next();
            if (!level.isLoaded(pos)) continue;                    // never load a chunk for this; keep it for later
            if (!(level.getBlockState(pos).getBlock() instanceof BellBlock)) { it.remove(); continue; }   // broken
            double d = from.distanceToSqr(Vec3.atCenterOf(pos));
            if (d <= bestSq) { bestSq = d; best = pos; }
        }
        return best;
    }

    /** Full rescan of the ship box: any bell counts, including player-placed ones (the structure is the marker). */
    private static void scanBells(ServerLevel level, ShipInfo info, long now) {
        BoundingBox box = info.box;
        info.bells.clear();
        info.partial = false;
        info.scannedAt = now;
        int minSy = Math.max(SectionPos.blockToSectionCoord(box.minY()), level.getMinSection());
        int maxSy = Math.min(SectionPos.blockToSectionCoord(box.maxY()), level.getMaxSection() - 1);
        for (int cx = SectionPos.blockToSectionCoord(box.minX()); cx <= SectionPos.blockToSectionCoord(box.maxX()); cx++) {
            for (int cz = SectionPos.blockToSectionCoord(box.minZ()); cz <= SectionPos.blockToSectionCoord(box.maxZ()); cz++) {
                if (!level.hasChunk(cx, cz)) { info.partial = true; continue; }   // FULL and in memory only; never force-load
                LevelChunk chunk = level.getChunk(cx, cz);
                for (int sy = minSy; sy <= maxSy; sy++) {
                    LevelChunkSection section = chunk.getSection(level.getSectionIndexFromSectionY(sy));
                    if (section.hasOnlyAir() || !section.maybeHas(s -> s.is(Blocks.BELL))) continue;
                    // Clip the 16^3 section to the ship box.
                    int x0 = Math.max(box.minX(), cx << 4), x1 = Math.min(box.maxX(), (cx << 4) + 15);
                    int y0 = Math.max(box.minY(), sy << 4), y1 = Math.min(box.maxY(), (sy << 4) + 15);
                    int z0 = Math.max(box.minZ(), cz << 4), z1 = Math.min(box.maxZ(), (cz << 4) + 15);
                    for (int y = y0; y <= y1; y++) {
                        for (int z = z0; z <= z1; z++) {
                            for (int x = x0; x <= x1; x++) {
                                if (section.getBlockState(x & 15, y & 15, z & 15).getBlock() instanceof BellBlock) {
                                    info.bells.add(new BlockPos(x, y, z));
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    public static final class ShipInfo {
        public final long key;               // ship.getChunkPos().toLong()
        public final BoundingBox box;        // ship.getBoundingBox()
        final List<BlockPos> bells = new ArrayList<>();
        long scannedAt = Long.MIN_VALUE / 2;   // first nearestBell always scans
        boolean partial;
        public long lastAlarmTick = Long.MIN_VALUE / 2;        // W5: any alarm
        public long lastPlayerAlarmTick = Long.MIN_VALUE / 2;  // W5: player-ring anti-spam

        ShipInfo(long key, BoundingBox box) {
            this.key = key;
            this.box = box;
        }
    }
}
