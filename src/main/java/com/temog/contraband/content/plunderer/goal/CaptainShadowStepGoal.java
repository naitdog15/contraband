// New (Captain mini-boss). Telegraphed blink behind the target; queues a chained CaptainFlurryGoal.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.weapon.ShadowStep;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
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
    private static final int[] OFFSETS = {0, 45, -45, 90, -90};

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
        return dist >= 5.0 && dist <= 16.0 && this.predictLanding(this.captain.getTarget()) != null;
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
        Level level = this.captain.level();
        Vec3 dest = null;
        if (this.landing != null) {
            Vec3 stand = ShadowStep.findStand(level, this.captain, this.landing.x, this.landing.y, this.landing.z);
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

    /** 1.6 blocks behind the target (opposite its head yaw), falling back around it; null if nothing is safe. */
    @Nullable
    private Vec3 predictLanding(@Nullable LivingEntity target) {
        if (target == null) return null;
        Level level = this.captain.level();
        double yawRad = Math.toRadians(target.getYHeadRot());
        // Facing = (-sin yaw, cos yaw); "behind" is its opposite.
        double behind = Math.atan2(Mth.cos((float) yawRad), -Mth.sin((float) yawRad)) + Math.PI;
        BlockPos home = this.captain.getShipHomePos();
        int reach = PlundererAICommon.SHIP_HOME_RESTRICT_RADIUS + 4;
        for (int offset : OFFSETS) {
            double a = behind + Math.toRadians(offset);
            double x = target.getX() + Math.cos(a) * 1.6;
            double z = target.getZ() + Math.sin(a) * 1.6;
            Vec3 stand = ShadowStep.findStand(level, this.captain, x, this.captain.getY(), z);
            if (stand == null || Math.abs(stand.y - this.captain.getY()) > 2.5) continue;
            if (home != null && stand.distanceToSqr(Vec3.atCenterOf(home)) > (double) (reach * reach)) continue;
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
