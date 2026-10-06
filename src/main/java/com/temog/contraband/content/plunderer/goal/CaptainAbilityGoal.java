// New (Captain mini-boss, no upstream equivalent). Shared base of the three Captain abilities, modeled on vanilla
// SpellcasterIllager.SpellcasterUseSpellGoal: a telegraphed warmup with the SPELLCASTING pose, then an effect.
// Vanilla timing facts this relies on: GoalSelector.tick() (canUse / start / stop) only runs every 2nd tick, so
// canUse() is throttled by game time (never a per-call counter) and every ability ticks itself every tick via
// requiresUpdateEveryTick(). Flags are fixed in the constructor (never in canUse), see SeatedMeleeGoal's class doc.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.PlundererVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

public abstract class CaptainAbilityGoal extends Goal {
    protected final PlundererEntity captain;
    /** Game time before which this ability may not start again (its own cooldown). */
    protected long cooldownUntil;
    /** canUse() throttle: compared with the game time, so it is correct whichever tick the selector polls on. */
    protected long nextEvalTick;
    /** Ticks since start(), counted in tick(). */
    protected int warmupTick;
    /** Set by the goal itself when its effect is done (or it gave up), read by canContinueToUse. */
    protected boolean done;
    private int noLosTicks;
    private boolean cancelled;

    /** True once the warmup gave up (line of sight lost); the goal must not perform its effect then. */
    protected boolean isCancelled() {
        return this.cancelled;
    }

    protected CaptainAbilityGoal(PlundererEntity captain) {
        this.captain = captain;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    /** True at most once per 10 ticks per goal; the shared canUse poll limiter. */
    protected boolean evalDue() {
        long now = this.captain.level().getGameTime();
        if (now < this.nextEvalTick) return false;
        this.nextEvalTick = now + 10;
        return true;
    }

    protected boolean baseCanUse() {
        return this.baseCanUse(false, false);
    }

    /**
     * Shared preconditions. {@code ignoreGap}: skip the global ability gap (chained Flurry, forced Crew Call);
     * {@code ignoreFlurryPending}: do not yield to a queued chained Flurry (only the Flurry itself passes true).
     */
    protected boolean baseCanUse(boolean ignoreGap, boolean ignoreFlurryPending) {
        PlundererEntity c = this.captain;
        if (c.getVariant() != PlundererVariant.CAPTAIN || !ContrabandConfig.Plunderer.CAPTAIN_MINIBOSS.get()) return false;
        if (!c.isAlive() || c.isPassenger() || c.isInWaterOrBubble() || c.isInLava()) return false;
        if (!ignoreGap && c.getNextAbilityTick() > c.level().getGameTime()) return false;
        if (!ignoreFlurryPending && c.isFlurryPending()) return false;
        LivingEntity target = c.getTarget();
        if (!targetEligible(target) || !c.hasLineOfSight(target)) return false;
        // Ship leash: pulled away from his ship he just fights as a plain melee plunderer (anti-kiting tradeoff).
        BlockPos home = c.getShipHomePos();
        int leash = PlundererAICommon.SHIP_HOME_RESTRICT_RADIUS;
        return home == null || c.distanceToSqr(Vec3.atCenterOf(home)) <= (double) (leash * leash);
    }

    protected boolean targetEligible(LivingEntity target) {
        return target != null && target.isAlive() && !CombatRangePolicy.isAllied(this.captain, target)
                && CombatRangePolicy.meleeEligible(this.captain, target);
    }

    @Override
    public boolean canContinueToUse() {
        return !this.done && !this.cancelled && this.captain.isAlive() && !this.captain.isPassenger()
                && !this.captain.isInWaterOrBubble() && this.targetEligible(this.captain.getTarget());
    }

    /** Common start(): reset, stop walking, raise the arms (action id) and play the prepare sound. */
    protected void begin(int action, int warmup, SoundEvent sound, float pitch) {
        this.warmupTick = 0;
        this.done = false;
        this.cancelled = false;
        this.noLosTicks = 0;
        this.captain.getNavigation().stop();
        this.captain.setAction(action);
        this.captain.setCastTicksLeft(warmup + 10);
        this.captain.playSound(sound, 1.0F, pitch);
    }

    @Override
    public void stop() {
        this.captain.setAction(PlundererEntity.ACTION_NONE);
        if (!this.cancelled) {
            long now = this.captain.level().getGameTime();
            this.captain.setNextAbilityTick(Math.max(this.captain.getNextAbilityTick(), now + 30));   // global gap
        }
    }

    /** Faces the target and holds still; called every tick of the warmup. */
    protected void faceAndHold() {
        LivingEntity target = this.captain.getTarget();
        if (target != null) this.captain.getLookControl().setLookAt(target, 30.0F, 30.0F);
        this.captain.getNavigation().stop();
    }

    /** Warmup only: more than 10 consecutive ticks without line of sight cancels the cast with no effect. */
    protected void trackLineOfSight() {
        LivingEntity target = this.captain.getTarget();
        if (target != null && this.captain.hasLineOfSight(target)) {
            this.noLosTicks = 0;
        } else if (++this.noLosTicks > 10) {
            long now = this.captain.level().getGameTime();
            this.cancelled = true;
            this.cooldownUntil = now + 40;
            this.captain.setNextAbilityTick(now + 20);
        }
    }

    /**
     * Difficulty first (Easy x1.3, Hard x0.85), then the phase 2 factor x0.65, rounded down. Read at cooldown-set
     * time.
     */
    protected int scaledCooldown(int normalPhase1Ticks) {
        double factor = switch (this.captain.level().getDifficulty()) {
            case EASY -> 1.3;
            case HARD -> 0.85;
            default -> 1.0;
        };
        double scaled = normalPhase1Ticks * factor;
        if (this.captain.isEnraged()) scaled *= 0.65;
        return (int) scaled;
    }

    protected ServerLevel serverLevel() {
        return (ServerLevel) this.captain.level();
    }

    /** {@code count} single particles on a horizontal ring (count 1 each; sendParticles needs count >= 1). */
    protected void ring(ParticleOptions particle, Vec3 center, int count, double radius) {
        ServerLevel level = this.serverLevel();
        for (int i = 0; i < count; i++) {
            double a = i * (Math.PI * 2.0 / count);
            level.sendParticles(particle, center.x + Math.cos(a) * radius, center.y, center.z + Math.sin(a) * radius,
                    1, 0.0, 0.0, 0.0, 0.0);
        }
    }
}
