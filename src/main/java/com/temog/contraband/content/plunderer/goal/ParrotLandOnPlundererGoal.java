// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/entities/goals/ParrotLandOnPlundererGoal.java
// (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits). A5 translation spec
// (docs/translation/A5.md) s3.3: only the owner lookup changes (LivingEntityTamable instead of a Moonlight attachment).
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.content.plunderer.LivingEntityTamable;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.PlundererParrotsFeature;

import net.minecraft.world.entity.animal.ShoulderRidingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

public class ParrotLandOnPlundererGoal extends Goal {
    private final ShoulderRidingEntity entity;
    private PlundererEntity plunderer;
    private boolean isSittingOnShoulder;

    public ParrotLandOnPlundererGoal(ShoulderRidingEntity entity) {
        this.entity = entity;
    }

    @Override
    public boolean canUse() {
        if (!PlundererParrotsFeature.isActive()) return false;                    // CONVENTIONS s10: goals re-check config
        if (!(LivingEntityTamable.getOwner(this.entity) instanceof PlundererEntity pl)) return false;
        this.plunderer = pl;
        boolean valid = !pl.isUnderWater() && !pl.isInPowderSnow && pl.isAlive() && !pl.isSleeping() && !pl.isAggressive();
        return !this.entity.isOrderedToSit() && valid && this.entity.canSitOnShoulder();
    }

    @Override
    public boolean isInterruptable() {
        return !this.isSittingOnShoulder;
    }

    @Override
    public void start() {
        this.isSittingOnShoulder = false;
    }

    @Override
    public void tick() {
        if (!this.isSittingOnShoulder && !this.entity.isInSittingPose() && !this.entity.isLeashed()) {
            double cheat = 0.25;
            if (this.entity.getBoundingBox().inflate(cheat).intersects(this.plunderer.getBoundingBox())) {
                this.isSittingOnShoulder = this.plunderer.setEntityOnShoulder(this.entity);
            }
        }
    }
}
