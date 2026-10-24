// New goal, no upstream equivalent. A swimming crewman with a live target at sea and no boat to take: melee only starts
// inside 18 blocks (4.5 against a mounted target), and the land path search is capped by FOLLOW_RANGE, so without this
// it just bobs where it landed. Boat goals (priority 2) keep precedence whenever a boat is usable or placeable.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.content.plunderer.PlundererEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

public class SwimChaseGoal extends Goal {
    private static final int REPATH_INTERVAL = 10;

    private final PlundererEntity mob;
    private int sinceRepath;

    public SwimChaseGoal(PlundererEntity mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public boolean canUse() {
        return this.applies();
    }

    @Override
    public boolean canContinueToUse() {
        return this.applies();
    }

    private boolean applies() {
        PlundererEntity m = this.mob;
        if (m.isRifleTaskActive() || m.isPassenger() || !m.isInWater() || !m.usesCrewBoatAi()) return false;
        LivingEntity target = m.getTarget();
        if (target == null || !PlundererAICommon.seaChaseHolds(m)) return false;
        if (CombatRangePolicy.isAllied(m, target) || CombatRangePolicy.isCoPassenger(m, target)) return false;
        // a usable boat is BoardBoatGoal / SummonBoatGoal's case (priority 2); melee owns the last stretch
        if (!m.isBoatLockedOut() && (PlundererAICommon.canUseReserveBoat(m)
                || BoardBoatGoal.findNearestBoardableBoat(m, BoardBoatGoal.CHASE_SEARCH_RADIUS, false) != null)) return false;
        return !CombatRangePolicy.meleeEligible(m, target);
    }

    @Override
    public void start() {
        this.sinceRepath = 0;
    }

    @Override
    public void stop() {
        this.mob.getNavigation().stop();
    }

    @Override
    public void tick() {
        LivingEntity target = this.mob.getTarget();
        if (target == null) return;
        this.mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
        if (++this.sinceRepath < REPATH_INTERVAL && !this.mob.getNavigation().isDone()) return;
        this.sinceRepath = 0;
        // The path search reaches only FOLLOW_RANGE; past it (open water, no obstacles worth routing round) swim straight.
        if (!this.mob.getNavigation().moveTo(target, 1.0D)) {
            this.mob.getMoveControl().setWantedPosition(target.getX(), target.getY(), target.getZ(), 1.0D);
        }
    }
}
