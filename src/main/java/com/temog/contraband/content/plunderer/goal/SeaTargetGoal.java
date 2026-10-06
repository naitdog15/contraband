// New (W3, DESIGN2 s2.3): villager target goal that also sees boats and swimmers at sea, from the tall decks.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.plunderer.PlundererEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

public class SeaTargetGoal<T extends LivingEntity> extends PlundererNearestAttackableTargetGoal<T> {

    public SeaTargetGoal(PlundererEntity mob, Class<T> type) {
        super(mob, type, 40, true, false, e -> isValid(mob, e));
    }

    private static boolean isValid(PlundererEntity mob, LivingEntity e) {
        return ContrabandConfig.Plunderer.HUNT_AT_SEA.get() && PlundererAICommon.isAtSea(e)
                && PlundererAICommon.withinSeaLeash(mob, e, PlundererAICommon.SEA_HUNT_LEASH);
    }

    /** Deck, quarterdeck and crow's-nest crews find boats 6-25 blocks below them (vanilla's box is only 4 tall). */
    @Override
    protected AABB getTargetSearchArea(double d) {
        return this.mob.getBoundingBox().inflate(d, 24.0D, d);
    }

    /** Landing does not drop the target (that would flip-flop); leaving the leash does. */
    @Override
    public boolean canContinueToUse() {
        return ContrabandConfig.Plunderer.HUNT_AT_SEA.get() && super.canContinueToUse() && this.target != null
                && PlundererAICommon.withinSeaLeash((PlundererEntity) this.mob, this.target, PlundererAICommon.SEA_HUNT_LEASH_KEEP);
    }
}
