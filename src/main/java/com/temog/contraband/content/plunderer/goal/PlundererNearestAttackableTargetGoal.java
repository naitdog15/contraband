// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/entities/goals/PlundererNearestAttackableTargetGoal.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.content.plunderer.PlundererEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

public class PlundererNearestAttackableTargetGoal<A extends LivingEntity> extends NearestAttackableTargetGoal<A> {

    public PlundererNearestAttackableTargetGoal(PlundererEntity mob, Class<A> targetType, boolean mustSee) {
        super(mob, targetType, mustSee);
    }

    public PlundererNearestAttackableTargetGoal(PlundererEntity mob, Class<A> targetType, boolean mustSee, Predicate<LivingEntity> targetPredicate) {
        super(mob, targetType, mustSee, targetPredicate);
    }

    public PlundererNearestAttackableTargetGoal(PlundererEntity mob, Class<A> targetType, boolean mustSee, boolean mustReach) {
        super(mob, targetType, mustSee, mustReach);
    }

    public PlundererNearestAttackableTargetGoal(PlundererEntity mob, Class<A> targetType, int randomInterval, boolean mustSee, boolean mustReach, @Nullable Predicate<LivingEntity> targetPredicate) {
        super(mob, targetType, randomInterval, mustSee, mustReach, targetPredicate);
    }

    public static final int SEA_CHASE_UNSEEN_MEMORY = 200;   // waves, hulls and boats break sight often at sea

    @Override
    public boolean canContinueToUse() {
        // A sea chase (diver or boat crew after a target in the water) keeps its target through broken sight and past
        // the land follow range, up to the sea keep-leash; ordinary combat keeps the vanilla 60 ticks.
        this.unseenMemoryTicks = isSeaChase((PlundererEntity) this.mob) ? SEA_CHASE_UNSEEN_MEMORY : 60;
        return super.canContinueToUse();
    }

    @Override
    protected double getFollowDistance() {
        double base = Math.max(((PlundererEntity) this.mob).getSpyglassMaxSeeDistance(), super.getFollowDistance());
        return isSeaChase((PlundererEntity) this.mob) ? Math.max(base, PlundererAICommon.SEA_HUNT_LEASH_KEEP) : base;
    }

    /** Shared with PlundererEntity's HurtByTargetGoal so a retaliation target survives a sea chase too. */
    public static boolean isSeaChase(PlundererEntity p) {
        return (p.getZone() == PlundererZones.PlundererZone.SEAS || p.hasBoatChaseRequest())
                && PlundererAICommon.hasSeaChaseTarget(p);
    }
}
