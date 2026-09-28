// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/entities/goals/FollowLivingOwnerGoal.java
// (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits). A5 translation spec
// (docs/translation/A5.md) s3.4: LivingEntityTamable static calls replace the Moonlight attachment, BlockPathTypes
// replaces PathType, and canContinueToUse adds an owner-liveness guard (HEAD decision, section 7 R3: kept).
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.content.plunderer.LivingEntityTamable;
import com.temog.contraband.content.plunderer.PlundererParrotsFeature;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.pathfinder.BlockPathTypes;

import java.util.EnumSet;

public class FollowLivingOwnerGoal extends Goal {
    private final PathfinderMob mob;
    private final double speedModifier;
    private final PathNavigation navigation;
    protected final float startDistance;
    protected final float stopDistance;
    private LivingEntity owner;
    private int timeToRecalcPath;
    private float oldWaterCost;

    public FollowLivingOwnerGoal(PathfinderMob mob, double speedModifier, float startDistance, float stopDistance) {
        this.mob = mob;
        this.speedModifier = speedModifier;
        this.navigation = mob.getNavigation();
        this.startDistance = startDistance;
        this.stopDistance = stopDistance;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        if (!(mob.getNavigation() instanceof net.minecraft.world.entity.ai.navigation.GroundPathNavigation)
                && !(mob.getNavigation() instanceof net.minecraft.world.entity.ai.navigation.FlyingPathNavigation)) {
            throw new IllegalArgumentException("Unsupported mob type for FollowLivingOwnerGoal");
        }
    }

    @Override
    public boolean canUse() {
        if (!PlundererParrotsFeature.isActive()) return false;
        LivingEntity owner = LivingEntityTamable.getOwner(this.mob);
        if (owner == null) return false;
        if (this.mob.distanceToSqr(owner) >= 144.0) return false;                  // = unableToMoveToOwner, one lookup
        if (this.mob.distanceToSqr(owner) < (double) (this.startDistance * this.startDistance)) return false;
        this.owner = owner;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        if (this.navigation.isDone() || this.owner == null || !this.owner.isAlive()) return false;
        if (LivingEntityTamable.unableToMoveToOwner(this.mob)) return false;
        return !(this.mob.distanceToSqr(this.owner) <= (double) (this.stopDistance * this.stopDistance));
    }

    @Override
    public void start() {
        this.timeToRecalcPath = 0;
        this.oldWaterCost = this.mob.getPathfindingMalus(BlockPathTypes.WATER);
        this.mob.setPathfindingMalus(BlockPathTypes.WATER, 0.0F);
    }

    @Override
    public void stop() {
        this.owner = null;
        this.navigation.stop();
        this.mob.setPathfindingMalus(BlockPathTypes.WATER, this.oldWaterCost);
    }

    @Override
    public void tick() {
        if (this.owner == null) return;
        this.mob.getLookControl().setLookAt(this.owner, 10.0F, (float) this.mob.getMaxHeadXRot());
        if (--this.timeToRecalcPath <= 0) {
            this.timeToRecalcPath = this.adjustedTickDelay(10);
            if (!this.mob.isLeashed() && !this.mob.isPassenger()) {
                if (this.mob.distanceToSqr(this.owner) >= 144.0) {
                    return;
                }
                this.navigation.moveTo(this.owner, this.speedModifier);
            }
        }
    }
}
