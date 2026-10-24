// New (plunderer v3, parrots lane). Caps the Plunderer parrots of one galleon by trimming shoulder parrots nobody can see.
package com.temog.contraband.content.plunderer;

import com.temog.contraband.config.ContrabandConfig;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Parrot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Crew finalizeSpawn runs per chunk on a WorldGenRegion with no shared per-structure state, so the cap cannot be
 * enforced at worldgen. Instead, every few seconds each loaded galleon counts its parrots (shoulder tags plus free
 * parrots linked to a live Plunderer) and wipes the surplus shoulder tags while no player is near. It only ever removes
 * shoulder tags: free parrots are counted, never discarded, so the count may briefly exceed the cap. Crew members'
 * parrots go before the Plunderlord's. Lives in this package for the protected shoulder setters. Galleons placed by
 * /place have no StructureStart and are not capped.
 */
public final class PlundererParrotCap {
    private static final int PASS_INTERVAL = 100;
    private static final int PASS_OFFSET = 41;          // spreads the load away from other `% 100` jobs
    private static final int SHIP_INTERVAL = 200;
    private static final double UNSEEN_RADIUS = 32.0;
    // Transient per-level throttle; weak so an unloaded level can be collected.
    private static final Map<ServerLevel, Long2LongOpenHashMap> NEXT_CHECK = new WeakHashMap<>();

    private record Slot(PlundererEntity p, boolean left, boolean lord, double playerDist) {}

    private PlundererParrotCap() {}

    static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel sl)
                || !PlundererParrotsFeature.isActive()) return;
        long now = sl.getGameTime();
        if (now % PASS_INTERVAL != PASS_OFFSET) return;
        int max = ContrabandConfig.PlundererParrots.MAX_PER_GALLEON.get();
        LongOpenHashSet seen = new LongOpenHashSet();
        for (PlundererEntity p : sl.getEntities(PlundererRegistry.PLUNDERER.get(), e -> e.isAlive() && !e.isDecoy())) {
            StructureStart ship = p.getCurrentShip();
            if (ship == null) continue;
            long key = ship.getChunkPos().toLong();
            if (!seen.add(key)) continue;
            Long2LongOpenHashMap next = NEXT_CHECK.computeIfAbsent(sl, l -> new Long2LongOpenHashMap());
            if (now < next.get(key)) continue;
            next.put(key, now + SHIP_INTERVAL);
            trim(sl, ship, max);
        }
    }

    private static void trim(ServerLevel sl, StructureStart ship, int max) {
        // Only judge the count when every chunk of the ship has its entities loaded (as CaptainShipLedger does).
        BoundingBox bb = ship.getBoundingBox();
        for (int cx = SectionPos.blockToSectionCoord(bb.minX()); cx <= SectionPos.blockToSectionCoord(bb.maxX()); cx++) {
            for (int cz = SectionPos.blockToSectionCoord(bb.minZ()); cz <= SectionPos.blockToSectionCoord(bb.maxZ()); cz++) {
                if (!sl.areEntitiesLoaded(ChunkPos.asLong(cx, cz))) return;
            }
        }
        AABB box = AABB.of(bb);

        List<Slot> slots = new ArrayList<>();
        for (PlundererEntity p : sl.getEntitiesOfClass(PlundererEntity.class, box, e -> e.isAlive() && !e.isDecoy())) {
            boolean left = isParrotTag(p.getShoulderEntityLeft());
            boolean right = isParrotTag(p.getShoulderEntityRight());
            if (!left && !right) continue;
            Player near = sl.getNearestPlayer(p, -1.0);
            double dist = near == null ? Double.MAX_VALUE : near.distanceToSqr(p);
            boolean lord = p.getVariant() == PlundererVariant.CAPTAIN;
            if (left) slots.add(new Slot(p, true, lord, dist));
            if (right) slots.add(new Slot(p, false, lord, dist));
        }
        // Count by a live, resolved owner, not by key presence: a stale link would otherwise count forever.
        int free = sl.getEntitiesOfClass(Parrot.class, box, par -> par.isAlive() && !par.isTame()
                && (PlundererParrotRevenge.isAvenging(par) || LivingEntityTamable.getOwner(par) instanceof PlundererEntity)).size();

        int excess = slots.size() + free - max;
        if (excess <= 0) return;
        // Crew first, then the Plunderlord; farthest from a player first within each group.
        slots.sort((a, b) -> a.lord() != b.lord() ? Boolean.compare(a.lord(), b.lord())
                : Double.compare(b.playerDist(), a.playerDist()));
        for (Slot s : slots) {
            if (excess <= 0) break;
            PlundererEntity p = s.p();
            if (sl.hasNearbyAlivePlayer(p.getX(), p.getY(), p.getZ(), UNSEEN_RADIUS)) continue;   // nobody sees a parrot vanish
            if (s.left()) p.setShoulderEntityLeft(new CompoundTag());
            else p.setShoulderEntityRight(new CompoundTag());
            excess--;
        }
        // Anything left over is a free parrot: it re-lands within seconds and a later pass trims it.
    }

    /** Same test as PlundererEntity#playShoulderEntityAmbientSound. */
    private static boolean isParrotTag(CompoundTag tag) {
        return !tag.isEmpty() && EntityType.byString(tag.getString("id")).filter(t -> t == EntityType.PARROT).isPresent();
    }
}
