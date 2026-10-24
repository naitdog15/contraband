// New (plunderer v2, lord lane). Guarantees one Plunderlord per galleon: a per-level ledger of ships already checked/covered, plus the retrofit spawn.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.Contraband;
import com.temog.contraband.content.galleon.GalleonFeature;
import com.temog.contraband.content.galleon.GalleonShips;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.PlundererFeature;
import com.temog.contraband.content.plunderer.PlundererRegistry;
import com.temog.contraband.content.plunderer.PlundererVariant;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Every galleon gets a Plunderlord. Worldgen alone could not promise it: the template pool's captain element rolled
 * at 1/13 per slot, so only 27-43% of galleons had one. The pool element is now plain plunderers and this ledger
 * does the guaranteeing: a plunderer aboard a galleon calls {@link #check} every 100 ticks; the first time a ship
 * (keyed by its StructureStart chunk) is seen with no live Plunderlord inside its box, one is spawned inside the
 * captain's quarters ({@link CaptainQuarters}), out of sight where possible, and the ship is recorded here (saved with
 * the level) so it is never checked again.
 * <p>
 * Retrofit edges, on purpose: an old ship whose captain was already killed gets one new Plunderlord, once; a ship
 * that rolled two captains at worldgen keeps both (nothing is removed); galleons placed by /place have no
 * StructureStart and are never covered.
 * <p>
 * Pirate ships: only ships in {@code #contraband:plunderlord_ships} (the galleon and the lord-class pirate ships) are
 * covered. A lordless ship (the sloop) is never given a Plunderlord and is never recorded here.
 */
public final class CaptainShipLedger extends SavedData {
    private static final String ID = "contraband_galleon_lords";

    /** StructureStart chunk keys of galleons known to have (or to have been given) a Plunderlord. */
    private final LongOpenHashSet ships = new LongOpenHashSet();
    // Transient per-level throttles; weak so an unloaded level can be collected.
    private static final Map<ServerLevel, Long2LongOpenHashMap> NEXT_CHECK = new WeakHashMap<>();
    private static final Map<ServerLevel, Long2IntOpenHashMap> FAILS = new WeakHashMap<>();

    static CaptainShipLedger get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(CaptainShipLedger::load, CaptainShipLedger::new, ID);
    }

    private static CaptainShipLedger load(CompoundTag tag) {
        CaptainShipLedger ledger = new CaptainShipLedger();
        for (long key : tag.getLongArray("Ships")) ledger.ships.add(key);
        return ledger;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putLongArray("Ships", this.ships.toLongArray());
        return tag;
    }

    private void mark(long key) {
        if (this.ships.add(key)) this.setDirty();
    }

    /** Called by a plunderer aboard a galleon (every 100 ticks); spawns the ship's Plunderlord if it has none. */
    public static void check(ServerLevel level, PlundererEntity p) {
        if (!PlundererFeature.enabled() || !GalleonFeature.enabled() || p.isDecoy() || !p.isAlive()) return;
        StructureStart ship = p.getCurrentShip();
        if (ship == null) return;
        // Lordless ships stop here, before the ledger, throttle and spawn work, and are not marked.
        if (!GalleonShips.hasPlunderlord(level, ship)) return;
        long key = ship.getChunkPos().toLong();
        CaptainShipLedger ledger = get(level);
        if (ledger.ships.contains(key)) return;

        long now = level.getGameTime();
        Long2LongOpenHashMap next = NEXT_CHECK.computeIfAbsent(level, l -> new Long2LongOpenHashMap());
        if (now < next.get(key)) return;
        next.put(key, now + 200);

        // Only judge "no Plunderlord" when every chunk of the ship has its entities loaded.
        BoundingBox box = ship.getBoundingBox();
        for (int cx = SectionPos.blockToSectionCoord(box.minX()); cx <= SectionPos.blockToSectionCoord(box.maxX()); cx++) {
            for (int cz = SectionPos.blockToSectionCoord(box.minZ()); cz <= SectionPos.blockToSectionCoord(box.maxZ()); cz++) {
                if (!level.areEntitiesLoaded(ChunkPos.asLong(cx, cz))) return;
            }
        }

        boolean hasLord = !level.getEntitiesOfClass(PlundererEntity.class, AABB.of(box),
                e -> e.isAlive() && !e.isDecoy() && e.getVariant() == PlundererVariant.CAPTAIN).isEmpty();
        if (hasLord) {
            ledger.mark(key);
            return;
        }

        Long2IntOpenHashMap failMap = FAILS.computeIfAbsent(level, l -> new Long2IntOpenHashMap());
        int fails = failMap.get(key);
        Vec3 spot = pickSpawn(level, p, ship, fails >= 10);
        if (spot == null) {
            failMap.put(key, fails + 1);
            return;
        }
        spawnLord(level, spot);
        ledger.mark(key);                       // even if the spawn was cancelled: the check must never loop
        Contraband.LOGGER.debug("Ship at {} had no Plunderlord; spawned one at {}", ship.getChunkPos(), spot);
    }

    /**
     * A stand inside the captain's quarters, unseen by players unless {@code allowSeen} (after 10 failed passes). Only when
     * that finds nothing (no layout, or the room is unusable) and {@code allowSeen} does the deck sampler run, and it
     * rejects the open deck, so he is never spawned out in the open.
     */
    @Nullable
    private static Vec3 pickSpawn(ServerLevel level, PlundererEntity probe, StructureStart ship, boolean allowSeen) {
        CaptainQuarters.Layout quarters = CaptainQuarters.of(level, ship, probe);
        if (quarters != null) {
            List<BlockPos> cells = new ArrayList<>(quarters.cellList());
            Collections.shuffle(cells, new java.util.Random(level.getRandom().nextLong()));
            for (int i = 0; i < Math.min(16, cells.size()); i++) {
                BlockPos cell = cells.get(i);
                Vec3 s = CaptainShipBounds.findShipStand(probe, cell.getX() + 0.5, cell.getY(), cell.getZ() + 0.5, ship);
                if (s != null && quarters.contains(BlockPos.containing(s)) && (allowSeen || !seenByPlayer(level, s))) return s;
            }
        }
        if (!allowSeen) return null;
        BoundingBox start = ship.getPieces().get(0).getBoundingBox();
        List<Integer> decks = GalleonShips.profile(ship).spawnDecks();   // galleon: 13, 11, 9, 8, 6
        int top = Math.min(start.maxY(), CaptainShipBounds.hullTopY(ship));
        RandomSource rnd = level.getRandom();
        for (int i = 0; i < 32; i++) {
            double x = start.minX() + rnd.nextInt(start.getXSpan()) + 0.5;
            double z = start.minZ() + rnd.nextInt(start.getZSpan()) + 0.5;
            // No deck list (pirate ships): any height from the hold up to the hull top, as CaptainHideGoal.planSpot samples.
            double yHint = decks.isEmpty() ? start.minY() + 1 + rnd.nextInt(Math.max(1, top - start.minY()))
                    : start.minY() + decks.get(rnd.nextInt(decks.size()));
            Vec3 stand = CaptainShipBounds.findShipStand(probe, x, yHint, z, ship);
            if (stand == null || CaptainQuarters.isOpenStand(level, probe, stand)) continue;
            return stand;
        }
        return null;
    }

    static boolean seenByPlayer(ServerLevel level, Vec3 stand) {
        Vec3 to = new Vec3(stand.x, stand.y + 1.6, stand.z);
        for (ServerPlayer player : level.players()) {
            double d2 = player.distanceToSqr(stand);
            if (d2 < 16.0 * 16.0) return true;
            if (d2 > 48.0 * 48.0) continue;
            Vec3 eye = player.getEyePosition();
            if (level.clip(new ClipContext(eye, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player))
                    .getType() == HitResult.Type.MISS) return true;
        }
        return false;
    }

    private static void spawnLord(ServerLevel level, Vec3 spot) {
        PlundererEntity lord = PlundererRegistry.PLUNDERER.get().create(level);
        if (lord == null) return;
        lord.moveTo(spot.x, spot.y, spot.z, level.getRandom().nextFloat() * 360.0F, 0.0F);
        lord.setVariant(PlundererVariant.CAPTAIN);
        lord.setPersistenceRequired();
        ForgeEventFactory.onFinalizeSpawn(lord, level, level.getCurrentDifficultyAt(BlockPos.containing(spot)),
                MobSpawnType.STRUCTURE, null, null);
        if (lord.isSpawnCancelled()) return;
        lord.setShipHome(BlockPos.containing(spot));
        level.addFreshEntity(lord);
    }
}
