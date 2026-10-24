// New (plunderer v3, parrots lane). A Plunderer's parrots turn on whoever killed the Plunderer they first sat on.
package com.temog.contraband.content.plunderer;

import com.temog.contraband.config.ContrabandConfig;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Parrot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.raid.Raider;
import net.minecraftforge.event.entity.living.LivingDeathEvent;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Server only. When a Plunderer dies to a living killer, parrots already flying free that are linked to him start
 * the revenge at once. Shoulder parrots are released by PlundererEntity#hurt only after the death event, so the
 * killer is also stamped on the dying body and picked up in {@link #onParrotJoin} when each parrot enters the level.
 */
public final class PlundererParrotRevenge {
    public static final String TARGET_KEY = "ContrabandRevengeTarget";   // UUID, on the parrot's ForgeData
    public static final String UNTIL_KEY = "ContrabandRevengeUntil";     // game time, on the parrot's ForgeData
    static final String SLAIN_BY_KEY = "ContrabandSlainBy";              // UUID, on the dying Plunderer's ForgeData
    static final int DURATION_TICKS = 1200;                              // 60 s
    private static final double FREE_PARROT_RADIUS = 32.0;

    private PlundererParrotRevenge() {}

    public static boolean enabled() {
        return PlundererParrotsFeature.isActive() && ContrabandConfig.PlundererParrots.AVENGE_OWNER.get();
    }

    /** Registered at LOWEST without receiveCancelled, so a cancelled death never triggers it. */
    static void onLivingDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof PlundererEntity p) || !(p.level() instanceof ServerLevel sl)
                || p.isDecoy() || !enabled()) return;
        LivingEntity killer = resolveKiller(p, event.getSource());
        if (killer == null) return;
        // The body stays in the level ~20 ticks (tickDeath) and is never saved after death: enough for the shoulder
        // parrots, which respawn after this event, to find the killer in onParrotJoin.
        p.getPersistentData().putUUID(SLAIN_BY_KEY, killer.getUUID());
        for (Parrot par : sl.getEntitiesOfClass(Parrot.class,
                p.getBoundingBox().inflate(FREE_PARROT_RADIUS, 16.0, FREE_PARROT_RADIUS),
                x -> x.isAlive() && !x.isTame() && LivingEntityTamable.isLinkedTo(x, p.getUUID()))) {
            start(par, killer);
        }
    }

    /** The shooter for projectiles, else vanilla kill credit. Null for friendly fire, parrots, and nobody. */
    @Nullable
    static LivingEntity resolveKiller(PlundererEntity dead, DamageSource source) {
        LivingEntity k = source.getEntity() instanceof LivingEntity le ? le : dead.getKillCredit();
        if (k == null || !k.isAlive() || k == dead) return null;
        if (k instanceof Raider || k instanceof Parrot) return null;
        if (k instanceof Player pl && (pl.isCreative() || pl.isSpectator())) return null;
        return k;
    }

    /**
     * Called when a vanilla parrot joins the level. EntityJoinLevelEvent fires inside addWithUUID, after
     * respawnEntityOnShoulder has written the first-owner key, and while the dead Plunderer is still in the level
     * (removal is at deathTime 20). On a chunk reload getEntity finds nothing and nothing happens.
     */
    static void onParrotJoin(Parrot parrot, ServerLevel sl) {
        LivingEntityTamable.backfillFirstOwner(parrot);
        if (!enabled() || parrot.isTame() || isAvenging(parrot)) return;
        UUID first = LivingEntityTamable.getFirstOwnerUUID(parrot);
        if (first == null) return;
        Entity o = sl.getEntity(first);
        if (!(o instanceof PlundererEntity p) || !p.isDeadOrDying() || !p.getPersistentData().hasUUID(SLAIN_BY_KEY)) return;
        if (sl.getEntity(p.getPersistentData().getUUID(SLAIN_BY_KEY)) instanceof LivingEntity killer && killer.isAlive()) {
            start(parrot, killer);
        }
    }

    static void start(Parrot parrot, LivingEntity killer) {
        if (!(parrot.level() instanceof ServerLevel sl) || !parrot.isAlive() || parrot.isTame()
                || sl.getDifficulty() == Difficulty.PEACEFUL) return;
        CompoundTag d = parrot.getPersistentData();
        d.putUUID(TARGET_KEY, killer.getUUID());
        d.putLong(UNTIL_KEY, sl.getGameTime() + DURATION_TICKS);
        sl.playSound(null, parrot.getX(), parrot.getY(), parrot.getZ(), SoundEvents.PARROT_HURT,
                parrot.getSoundSource(), 1.0F, 1.5F);                                  // a shrill squawk
        sl.sendParticles(ParticleTypes.ANGRY_VILLAGER, parrot.getX(), parrot.getEyeY() + 0.3, parrot.getZ(),
                2, 0.2, 0.1, 0.2, 0.0);
    }

    public static boolean isAvenging(Parrot parrot) {
        return parrot.getPersistentData().hasUUID(TARGET_KEY);
    }

    /** Ends the revenge. The first-owner key stays: the corpse is gone ~20 ticks after death, so it cannot re-trigger. */
    public static void clear(Parrot parrot) {
        CompoundTag d = parrot.getPersistentData();
        d.remove(TARGET_KEY);
        d.remove(UNTIL_KEY);
    }
}
