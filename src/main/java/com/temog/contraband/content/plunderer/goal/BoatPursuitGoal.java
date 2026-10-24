// New (W3, DESIGN2 s2.4): the boat driver chases a target at sea, then rams/strikes from its own boat.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.control.BoatPathNavigation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.vehicle.Boat;

import java.util.EnumSet;

public class BoatPursuitGoal extends Goal {
    private static final double CLOSE = 3.0D;
    private static final double VERTICAL_REACH = 2.5D;   // 'close' also needs this, or a swimmer far below stalls the boat
    private static final int THROTTLE = 10;
    private static final int REPATH = 20;
    private static final int PROGRESS_INTERVAL = 100;

    private final PlundererEntity mob;
    private long nextEval;
    private int sinceRepath;
    private int attackCooldown;
    private long progressCheckTick;
    private double bestDist;

    public BoatPursuitGoal(PlundererEntity mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    /** Whether this goal could pursue the target (everything but the throttle and give-up cooldown); MeleeAttackGoalWhenInRange yields only then. */
    public static boolean canPursue(PlundererEntity mob, LivingEntity target) {
        if (!ContrabandConfig.Plunderer.HUNT_AT_SEA.get() || !ContrabandConfig.Plunderer.USE_BOATS.get()) return false;
        if (!mob.usesCrewBoatAi()) return false;   // v3 boats: the Plunderlord is not boat crew
        if (!(mob.getControlledVehicle() instanceof Boat) || !(mob.getNavigation() instanceof BoatPathNavigation)) return false;
        if (mob.level().getGameTime() < mob.getSeaPursuitGiveUpUntil()) return false;   // gave up: melee takes over (it no longer yields)
        return target != null && target.isAlive() && PlundererAICommon.isAtSea(target)
                && !CombatRangePolicy.isCoPassenger(mob, target) && !CombatRangePolicy.isAllied(mob, target)
                && PlundererAICommon.withinSeaLeash(mob, target, PlundererAICommon.SEA_HUNT_LEASH);
    }

    @Override
    public boolean canUse() {
        long now = this.mob.level().getGameTime();
        if (now < this.nextEval) return false;
        this.nextEval = now + THROTTLE;
        return canPursue(this.mob, this.mob.getTarget());
    }

    @Override
    public boolean canContinueToUse() {
        return canPursue(this.mob, this.mob.getTarget());
    }

    @Override
    public void start() {
        LivingEntity target = this.mob.getTarget();
        this.sinceRepath = 0;
        this.attackCooldown = 0;
        this.bestDist = hdist(target);
        this.progressCheckTick = this.mob.level().getGameTime() + PROGRESS_INTERVAL;
        this.mob.getNavigation().moveTo(target, 1.0D);
    }

    @Override
    public void stop() {
        this.mob.getNavigation().stop();
    }

    private double hdist(LivingEntity target) {
        return Math.sqrt((target.getX() - this.mob.getX()) * (target.getX() - this.mob.getX())
                + (target.getZ() - this.mob.getZ()) * (target.getZ() - this.mob.getZ()));
    }

    @Override
    public void tick() {
        LivingEntity target = this.mob.getTarget();
        if (target == null) return;
        long now = this.mob.level().getGameTime();
        this.mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
        this.attackCooldown = Math.max(this.attackCooldown - 1, 0);
        double dist = hdist(target);
        boolean close = dist <= CLOSE && Math.abs(target.getY() - this.mob.getY()) <= VERTICAL_REACH;
        if (!close) {
            if (++this.sinceRepath >= REPATH || this.mob.getNavigation().isDone()) {
                this.sinceRepath = 0;
                this.mob.getNavigation().moveTo(target, 1.0D);
            }
        } else {
            this.mob.getNavigation().stop();
            if (this.mob.getVehicle() instanceof Boat boat) SeatedMeleeGoal.haltBoat(boat);
            // vanilla melee reach (~1.4) is too short between two boats
            if (this.attackCooldown <= 0 && this.mob.distanceToSqr(target) <= 9.0D && this.mob.hasLineOfSight(target)) {
                this.mob.swing(InteractionHand.MAIN_HAND);
                this.mob.doHurtTarget(target);
                this.attackCooldown = 20;
            }
        }
        if (now >= this.progressCheckTick) {
            // 3-D reach, not horizontal: a swimmer directly below the boat is 'close' horizontally but never hittable
            if (this.bestDist - dist < 2.0D && this.mob.distanceToSqr(target) > 9.0D) {
                this.mob.setSeaPursuitGiveUpUntil(now + 200);   // not closing in (stuck or outrun): let other goals have the boat
                return;
            }
            this.bestDist = dist;
            this.progressCheckTick = now + PROGRESS_INTERVAL;
        }
    }
}
