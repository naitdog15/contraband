// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/entities/goals/MeleeAttackGoalWhenInRange.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
// Combat switch (LEAD-PLAN-combat-switch.md S1-S3): range/below/flying gating now lives entirely in
// CombatRangePolicy.meleeEligible, replacing the old fixed-FOLLOW_RANGE check (this class is Plunderer-only).
package com.temog.contraband.content.plunderer.goal;

import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;

public class MeleeAttackGoalWhenInRange extends MeleeAttackGoal {

    public MeleeAttackGoalWhenInRange(PathfinderMob mob, double speedModifier, boolean followingTargetEvenIfNotSeen) {
        super(mob, speedModifier, followingTargetEvenIfNotSeen);
    }

    @Override
    public boolean canUse() {
        // SB3: a co-passenger (e.g. the other seat of a shared boat) is SeatedMeleeGoal's case, not this one - it
        // has no pathing, and vanilla MeleeAttackGoal#canUse would otherwise try to createPath to a co-located
        // target.
        return CombatRangePolicy.meleeEligible(this.mob, this.mob.getTarget())
                && !CombatRangePolicy.isCoPassenger(this.mob, this.mob.getTarget())
                && super.canUse();
    }

    @Override
    public boolean canContinueToUse() {
        return CombatRangePolicy.meleeEligible(this.mob, this.mob.getTarget())
                && !CombatRangePolicy.isCoPassenger(this.mob, this.mob.getTarget())
                && super.canContinueToUse();
    }
}
