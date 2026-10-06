// New (Captain mini-boss). Static helpers for the Captain's summoned crew: lookup, variant pool, spawn and dismissal.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.PlundererRegistry;
import com.temog.contraband.content.plunderer.PlundererVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class CaptainCrew {
    private CaptainCrew() {}

    /** Every other live plunderer within 64 blocks of the Captain (the single query a cast makes). */
    public static List<PlundererEntity> plunderersAround(PlundererEntity captain) {
        return captain.level().getEntitiesOfClass(PlundererEntity.class, captain.getBoundingBox().inflate(64.0),
                e -> e != captain && e.isAlive());
    }

    /** The subset of {@code all} owned by {@code owner}. */
    public static List<PlundererEntity> aliveCrew(List<PlundererEntity> all, UUID owner) {
        List<PlundererEntity> crew = new ArrayList<>();
        for (PlundererEntity e : all) if (owner.equals(e.getCrewOwner())) crew.add(e);
        return crew;
    }

    public static int countWithin(List<PlundererEntity> all, PlundererEntity center, double radius) {
        int n = 0;
        for (PlundererEntity e : all) if (e.distanceToSqr(center) <= radius * radius) n++;
        return n;
    }

    /** P1: cutthroat 45 / gunner 25 / plunderer 30. P2: cutthroat 35 / gunner 25 / plunderer 20 / brute 20. */
    public static PlundererVariant pickVariant(RandomSource random, boolean enraged, boolean crewGunnerAlive) {
        PlundererVariant[] pool = enraged
                ? new PlundererVariant[]{PlundererVariant.CUTTHROAT, PlundererVariant.GUNNER, PlundererVariant.PLUNDERER, PlundererVariant.BRUTE}
                : new PlundererVariant[]{PlundererVariant.CUTTHROAT, PlundererVariant.GUNNER, PlundererVariant.PLUNDERER};
        int[] weight = enraged ? new int[]{35, 25, 20, 20} : new int[]{45, 25, 30};
        int total = 0;
        for (int i = 0; i < pool.length; i++) if (!(crewGunnerAlive && pool[i] == PlundererVariant.GUNNER)) total += weight[i];
        int roll = random.nextInt(total);
        for (int i = 0; i < pool.length; i++) {
            if (crewGunnerAlive && pool[i] == PlundererVariant.GUNNER) continue;
            roll -= weight[i];
            if (roll < 0) return pool[i];
        }
        return PlundererVariant.PLUNDERER;
    }

    /**
     * Spawns one crew member at {@code spot}; null if nothing was spawned. Order matters (as in SpawnEntityWithPassengersFeature): variant BEFORE
     * finalizeSpawn, otherwise the spawn would roll a random loadout, a parrot and a reserve boat first.
     */
    @Nullable
    public static PlundererEntity spawnCrew(ServerLevel level, PlundererEntity captain, Vec3 spot, @Nullable LivingEntity target,
                                    boolean crewGunnerAlive) {
        PlundererEntity crew = PlundererRegistry.PLUNDERER.get().create(level);
        if (crew == null) return null;
        float yaw = target == null ? captain.getYRot()
                : (float) (Mth.atan2(target.getZ() - spot.z, target.getX() - spot.x) * (180.0F / (float) Math.PI)) - 90.0F;
        crew.moveTo(spot.x, spot.y, spot.z, yaw, 0.0F);
        crew.setVariant(pickVariant(level.getRandom(), captain.isEnraged(), crewGunnerAlive));
        ForgeEventFactory.onFinalizeSpawn(crew, level, level.getCurrentDifficultyAt(BlockPos.containing(spot)),
                MobSpawnType.MOB_SUMMONED, null, null);
        if (crew.isSpawnCancelled()) return null;
        crew.becomeCrew(captain.getUUID());
        crew.setTarget(captain.getTarget());
        BlockPos home = captain.getShipHomePos();
        if (home != null) crew.setShipHome(home);
        level.sendParticles(ParticleTypes.POOF, spot.x, spot.y + 0.5, spot.z, 6, 0.3, 0.4, 0.3, 0.02);
        level.sendParticles(ParticleTypes.SMOKE, spot.x, spot.y + 0.5, spot.z, 4, 0.3, 0.4, 0.3, 0.02);
        level.playSound(null, spot.x, spot.y, spot.z, SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.HOSTILE, 0.6F, 1.0F);
        level.addFreshEntity(crew);
        captain.addCrewSummoned(1);
        return crew;
    }

    /** Captain died: every crew member he summoned vanishes with a puff and no loot. */
    public static void dismiss(PlundererEntity captain) {
        if (!(captain.level() instanceof ServerLevel level)) return;
        UUID id = captain.getUUID();
        for (PlundererEntity crew : aliveCrew(level.getEntitiesOfClass(PlundererEntity.class,
                captain.getBoundingBox().inflate(64.0), e -> e != captain), id)) {
            level.sendParticles(ParticleTypes.POOF, crew.getX(), crew.getY() + 1.0, crew.getZ(), 8, 0.3, 0.5, 0.3, 0.02);
            crew.discard();
        }
    }
}
