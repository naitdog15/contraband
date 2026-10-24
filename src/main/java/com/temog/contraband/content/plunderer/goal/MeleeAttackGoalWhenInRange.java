// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/entities/goals/MeleeAttackGoalWhenInRange.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
// Combat switch (LEAD-PLAN-combat-switch.md S1-S3): range/below/flying gating now lives entirely in
// CombatRangePolicy.meleeEligible, replacing the old fixed-FOLLOW_RANGE check (this class is Plunderer-only).
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.content.plunderer.PlundererEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import com.temog.contraband.config.ContrabandConfig;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.vehicle.Boat;

public class MeleeAttackGoalWhenInRange extends MeleeAttackGoal {

    public MeleeAttackGoalWhenInRange(PathfinderMob mob, double speedModifier, boolean followingTargetEvenIfNotSeen) {
        super(mob, speedModifier, followingTargetEvenIfNotSeen);
    }

    @Override
    public boolean canUse() {
        if (this.mob instanceof PlundererEntity rifleP && rifleP.isRifleTaskActive()) return false;   // exclusive gunner rifle task
        // SB3: a co-passenger (e.g. the other seat of a shared boat) is SeatedMeleeGoal's case, not this one - it
        // has no pathing, and vanilla MeleeAttackGoal#canUse would otherwise try to createPath to a co-located
        // target.
        return CombatRangePolicy.meleeEligible(this.mob, this.mob.getTarget())
                && !CombatRangePolicy.isCoPassenger(this.mob, this.mob.getTarget())
                && !seaPursuit()
                && super.canUse();
    }

    @Override
    public boolean canContinueToUse() {
        if (this.mob instanceof PlundererEntity rifleP && rifleP.isRifleTaskActive()) return false;   // exclusive gunner rifle task
        return CombatRangePolicy.meleeEligible(this.mob, this.mob.getTarget())
                && !CombatRangePolicy.isCoPassenger(this.mob, this.mob.getTarget())
                && !seaPursuit()
                && super.canContinueToUse();
    }

    /** W3: a boat driver chasing a target at sea is BoatPursuitGoal's case (same priority, registered first). */
    private boolean seaPursuit() {
        LivingEntity target = this.mob.getTarget();
        return target != null && this.mob instanceof PlundererEntity p && BoatPursuitGoal.canPursue(p, target);
    }
}
