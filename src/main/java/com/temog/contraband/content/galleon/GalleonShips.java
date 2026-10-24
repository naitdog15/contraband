package com.temog.contraband.content.galleon;

import com.temog.contraband.Contraband;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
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
 * W4 (DESIGN2 s6.2): "which ship is this" lookups and the per-ship bell cache the ship alarm uses.
 * A ship is any structure in {@link #SHIPS} (the galleon and the pirate ships); only those in {@link #LORD_SHIPS} get a
 * Plunderlord and captain's quarters.
 * Only naturally generated ships are found: vanilla /place structure records no StructureStart or references.
 * Everything is transient (no SavedData) and main-thread only; callers pass positions in loaded chunks.
 */
public final class GalleonShips {
    private GalleonShips() {}

    /** The original galleon. It is listed in both tags below; nothing looks it up by key any more. */
    public static final ResourceKey<Structure> GALLEON_KEY = ResourceKey.create(Registries.STRUCTURE, Contraband.id("galleon"));

    /** Structures the crew AI treats as ships (ropes, boats, alarm, bells, parrot cap, ship pathing). Must list the galleon. */
    public static final TagKey<Structure> SHIPS = TagKey.create(Registries.STRUCTURE, Contraband.id("plunderer_ships"));
    /** The ships among {@link #SHIPS} that get a Plunderlord (CaptainShipLedger) and quarters. Must list the galleon. */
    public static final TagKey<Structure> LORD_SHIPS = TagKey.create(Registries.STRUCTURE, Contraband.id("plunderlord_ships"));

    private static final int RESCAN_TICKS = 6000;
    private static final int RESCAN_TICKS_INCOMPLETE = 600;   // no bell found yet, or some chunk was unloaded

    private static final Map<ServerLevel, Long2ObjectOpenHashMap<ShipInfo>> INFOS = new WeakHashMap<>();

    /** Ship start with a PIECE containing pos (a block on the ship: bells), or null. */
    @Nullable
    public static StructureStart shipWithPieceAt(ServerLevel level, BlockPos pos) {
        StructureStart start = level.structureManager().getStructureWithPieceAt(pos, SHIPS);
        return start.isValid() ? start : null;
    }

    /** Ship start whose overall bounding box contains pos (anything "on board", incl. water between pieces), or null. */
    @Nullable
    public static StructureStart shipAt(ServerLevel level, BlockPos pos) {
        // Tag form of StructureManager.getStructureAt, which only takes a single Structure. startsForStructure returns
        // valid starts only.
        Registry<Structure> registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (StructureStart start : level.structureManager().startsForStructure(new ChunkPos(pos), s -> isIn(registry, s, SHIPS))) {
            if (start.getBoundingBox().isInside(pos)) return start;
        }
        return null;
    }

    /** True when this ship gets a Plunderlord: its structure is in {@link #LORD_SHIPS}. */
    public static boolean hasPlunderlord(ServerLevel level, StructureStart ship) {
        return isIn(level.registryAccess().registryOrThrow(Registries.STRUCTURE), ship.getStructure(), LORD_SHIPS);
    }

    /** The ship's hull profile: its {@code ship_profile}, or the galleon's values (galleon.json has none). */
    public static GalleonStructure.ShipProfile profile(StructureStart ship) {
        return ship.getStructure() instanceof GalleonStructure g ? g.profile() : GalleonStructure.ShipProfile.GALLEON;
    }

    /** The holder test vanilla uses in StructureManager.getStructureWithPieceAt(BlockPos, TagKey). */
    private static boolean isIn(Registry<Structure> registry, Structure structure, TagKey<Structure> tag) {
        return registry.getHolder(registry.getId(structure)).map(h -> h.is(tag)).orElse(false);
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
