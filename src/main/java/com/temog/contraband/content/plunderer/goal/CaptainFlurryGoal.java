// New (Captain mini-boss). Three (phase 2: four) fast cutlass swings after a short telegraph; chained after a Shadow Step.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.weapon.CutlassCombat;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

public class CaptainFlurryGoal extends CaptainAbilityGoal {
    private static final int[] SWINGS_P1 = {0, 7, 14};
    private static final int[] SWINGS_P2 = {0, 6, 12, 18};
    private static final double HIT_RANGE = 3.6;
    /** cos(55 degrees): half of the 110 degree frontal hit cone. */
    private static final double CONE_COS = 0.5736;

    private boolean chained;
    private int warmup;
    private int[] swings = SWINGS_P1;
    private int nextSwing;

    public CaptainFlurryGoal(PlundererEntity captain) {
        super(captain);
    }

    @Override
    public boolean canUse() {
        boolean chain = this.captain.isFlurryPending();
        LivingEntity target = this.captain.getTarget();
        if (chain) {
            // Chained: ignores the poll throttle, the global gap and its own cooldown (the blink just set them).
            if (!this.baseCanUse(true, true)) return false;
            return this.captain.distanceTo(target) <= 6.0;
        }
        if (!this.evalDue() || this.captain.level().getGameTime() < this.cooldownUntil || !this.baseCanUse()) return false;
        return this.captain.distanceTo(target) <= HIT_RANGE;
    }

    @Override
    public void start() {
        this.chained = this.captain.isFlurryPending();
        this.warmup = this.chained ? 10 : 12;
        this.swings = this.captain.isEnraged() ? SWINGS_P2 : SWINGS_P1;
        this.nextSwing = 0;
        this.begin(PlundererEntity.ACTION_CAST_FLURRY, this.warmup, SoundEvents.EVOKER_PREPARE_ATTACK, 1.3F);
        this.cooldownUntil = this.captain.level().getGameTime() + this.scaledCooldown(100);
    }

    @Override
    public void tick() {
        LivingEntity target = this.captain.getTarget();
        if (target == null || this.done) return;
        this.faceAndHold();
        this.warmupTick++;
        if (this.warmupTick < this.warmup) {
            this.trackLineOfSight();
            return;
        }
        if (this.warmupTick == this.warmup) {   // telegraph over: arms down, sword out
            this.captain.setAction(PlundererEntity.ACTION_NONE);
            this.captain.setAggressive(true);
        }
        int sinceExecute = this.warmupTick - this.warmup;
        if (this.nextSwing < this.swings.length && sinceExecute >= this.swings[this.nextSwing]) {
            this.swing(target, this.nextSwing);
            this.nextSwing++;
        }
        // Last swing plus 8 ticks of recovery.
        if (sinceExecute >= this.swings[this.swings.length - 1] + 8) this.done = true;
    }

    private void swing(LivingEntity target, int index) {
        PlundererEntity c = this.captain;
        c.swing(InteractionHand.MAIN_HAND);
        c.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 1.0F + 0.1F * index);
        double dx = target.getX() - c.getX();
        double dz = target.getZ() - c.getZ();
        double horiz = Math.sqrt(dx * dx + dz * dz);
        if (c.distanceTo(target) <= HIT_RANGE && this.inFrontalCone(dx, dz, horiz)) {
            // Clamped so an old golden-sword Captain (10 attack) does not out-damage the cutlass one.
            float damage = Math.min(0.4F * (float) c.getAttributeValue(Attributes.ATTACK_DAMAGE), 4.0F);
            CutlassCombat.strike(c, target, damage, index > 0);
        }
        if (index == 0 && horiz > 2.0 && c.onGround()) {
            Vec3 dir = new Vec3(dx / horiz, 0.0, dz / horiz);
            c.setDeltaMovement(dir.x * 0.45, 0.2, dir.z * 0.45);
        }
    }

    /** Horizontal 110 degree cone in front of the head yaw. */
    private boolean inFrontalCone(double dx, double dz, double horiz) {
        if (horiz < 1.0E-4) return true;
        double yaw = Math.toRadians(this.captain.getYHeadRot());
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        return (fx * dx + fz * dz) / horiz >= CONE_COS;
    }

    @Override
    public void stop() {
        super.stop();
        this.captain.setAggressive(false);
        this.captain.clearFlurryQueue();
    }
}
