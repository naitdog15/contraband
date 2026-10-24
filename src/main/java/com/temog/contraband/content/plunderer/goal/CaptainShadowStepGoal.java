// New (Captain mini-boss). Telegraphed blink behind the target (behind-only, inside ship bounds); queues a chained CaptainFlurryGoal.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.weapon.CutlassCombat;
import com.temog.contraband.content.plunderer.weapon.ShadowStep;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class CaptainShadowStepGoal extends CaptainAbilityGoal {
    private static final int WARMUP = 20;
    /** The predicted landing stops following the target this many ticks into the warmup (the dodge window is the rest). */
    private static final int LOCK_TICK = 12;
    /** Angular offsets tried around "directly behind the target", in order (degrees). */
    private static final int[] OFFSETS = {0, 20, -20, 40, -40};

    @Nullable
    private Vec3 landing;

    public CaptainShadowStepGoal(PlundererEntity captain) {
        super(captain);
    }

    @Override
    public boolean canUse() {
        if (!this.evalDue()) return false;
        if (this.captain.level().getGameTime() < this.cooldownUntil || !this.baseCanUse()) return false;
        double dist = this.captain.distanceTo(this.captain.getTarget());
        // No reachable landing (perched target, water, rail): do not freeze for a cast that would fizzle.
        return dist >= 3.0 && dist <= 16.0 && !this.captain.isMirageInvisible() && this.predictLanding(this.captain.getTarget()) != null;
    }

    @Override
    public void start() {
        this.begin(PlundererEntity.ACTION_CAST_STEP, WARMUP, SoundEvents.EVOKER_PREPARE_ATTACK, 0.9F);
        this.landing = this.predictLanding(this.captain.getTarget());
    }

    @Override
    public void tick() {
        LivingEntity target = this.captain.getTarget();
        if (target == null || this.done) return;
        this.faceAndHold();
        this.trackLineOfSight();
        if (this.isCancelled()) return;
        this.warmupTick++;
        if (this.warmupTick % 4 == 0) this.ring(ParticleTypes.PORTAL, this.captain.position().add(0.0, 1.0, 0.0), 10, 0.8);
        // Follow the target until the lock, then freeze the mark so a sidestep in the last 8 ticks dodges the blink.
        if (this.warmupTick <= LOCK_TICK && (this.warmupTick % 5 == 0 || this.warmupTick == LOCK_TICK))
            this.landing = this.predictLanding(target);
        if (this.warmupTick % 5 == 0 && this.landing != null) {
            this.serverLevel().sendParticles(ParticleTypes.SMOKE, this.landing.x, this.landing.y + 0.5, this.landing.z, 6, 0.1, 0.5, 0.1, 0.01);
            this.serverLevel().sendParticles(ParticleTypes.PORTAL, this.landing.x, this.landing.y + 0.5, this.landing.z, 3, 0.2, 0.4, 0.2, 0.1);
        }
        if (this.warmupTick >= WARMUP) this.perform(target);
    }

    private void perform(LivingEntity target) {
        this.done = true;
        long now = this.captain.level().getGameTime();
        Vec3 dest = null;
        if (this.landing != null) {
            Vec3 stand = CaptainShipBounds.findShipStand(this.captain, this.landing.x, this.landing.y, this.landing.z);
            if (stand != null) {
                double dx = stand.x - target.getX();
                double dz = stand.z - target.getZ();
                if (dx * dx + dz * dz <= 9.0) dest = stand;
            }
        }
        if (dest == null) dest = this.predictLanding(target);   // one recompute
        if (dest == null) {
            this.captain.setNextAbilityTick(now + 40);   // nowhere to land: short goal cooldown only
            this.cooldownUntil = now + 80;
            return;
        }
        boolean enraged = this.captain.isEnraged();
        ShadowStep.blink(this.serverLevel(), this.captain, dest, enraged);
        // Phase 2: 40 tick invisibility (same signature as blink's, so one hit still cancels it); the smoke trail is
        // driven from PlundererEntity#customServerAiStep.
        if (enraged) this.captain.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 40, 0, false, false, false));
        this.captain.queueFlurry(now + 40);
        this.cooldownUntil = now + this.scaledCooldown(160);
        this.captain.setNextAbilityTick(now + 30);
    }

    /** 1.6 blocks out of the target's back (body yaw), within the backstab cone and the ship's bounds; null if nothing is safe. */
    @Nullable
    private Vec3 predictLanding(@Nullable LivingEntity target) {
        if (target == null) return null;
        Level level = this.captain.level();
        Vec3 back = CutlassCombat.backDirection(target);
        for (int offset : OFFSETS) {
            double a = Math.toRadians(offset);
            double bx = back.x * Math.cos(a) - back.z * Math.sin(a);
            double bz = back.x * Math.sin(a) + back.z * Math.cos(a);
            Vec3 stand = CaptainShipBounds.findShipStand(this.captain, target.getX() + bx * 1.6, target.getY(), target.getZ() + bz * 1.6);
            if (stand == null || Math.abs(stand.y - target.getY()) > 1.5) continue;
            if (!CutlassCombat.isBehindPosition(target, stand.x, stand.z)) continue;
            Vec3 eyeFrom = this.captain.getEyePosition();
            Vec3 eyeTo = stand.add(0.0, this.captain.getEyeHeight(), 0.0);
            if (level.clip(new ClipContext(eyeFrom, eyeTo, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this.captain))
                    .getType() != HitResult.Type.MISS) continue;
            return stand;
        }
        return null;
    }

    @Override
    public void stop() {
        super.stop();
        this.landing = null;
    }
}
