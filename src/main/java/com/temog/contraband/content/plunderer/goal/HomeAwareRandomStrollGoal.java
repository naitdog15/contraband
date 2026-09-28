// New goal, no upstream equivalent. Astra correction C1 (docs/impl/plunderer-ai-tidy/, 2026-09-27): the first pass had
// PlundererEntity#setShipHome call vanilla Mob#restrictTo to bias idle wandering homeward, but Mob's restriction is
// shared AI state, not an idle-only boundary: UseCannonBlockGoal#findNearestBlock explicitly consults
// mob.isWithinRestriction(pos) when picking a cannon (vanilla MoveToBlockGoal.findNearestBlock does the same, and
// UseCannonBlockGoal preserves that check), so a home restriction could exclude an otherwise-usable deck cannon far
// from the recorded home. Fix: PlundererEntity#setShipHome no longer touches restrictTo at all; this goal (replacing
// plain RandomStrollGoal at goalSelector priority 8) does its own distance check instead, so the homeward bias is
// scoped to idle wandering only and never leaks into cannon selection, target selection or pathing elsewhere.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.content.plunderer.PlundererEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

/**
 * Low-priority idle-wandering goal (suggested goalSelector priority 8, same slot vanilla RandomStrollGoal held).
 * With no recorded ship home, behaves exactly like vanilla {@code RandomStrollGoal(mob, 0.6)}
 * ({@link LandRandomPos#getPos} with the same 10/7 radii). With a home, picks an ordinary nearby stroll target while
 * within {@link PlundererAICommon#SHIP_HOME_RESTRICT_RADIUS} blocks of it, and otherwise heads back toward home
 * instead of wandering further away (letting {@link ReturnToShipGoal}, priority 7, take over with directed/repathed
 * movement once the larger {@link PlundererAICommon#SHIP_HOME_RETURN_TRIGGER_RADIUS} is crossed).
 */
public class HomeAwareRandomStrollGoal extends Goal {
    private static final int STROLL_INTERVAL = 120; // vanilla RandomStrollGoal's default interval
    private static final double SPEED_MODIFIER = 0.6D; // matches the RandomStrollGoal(this, 0.6) this replaces
    private static final int HORIZONTAL_RADIUS = 10; // vanilla RandomStrollGoal's own LandRandomPos.getPos radii
    private static final int VERTICAL_RADIUS = 7;

    private final PlundererEntity plunderer;
    private double x;
    private double y;
    private double z;

    public HomeAwareRandomStrollGoal(PlundererEntity plunderer) {
        this.plunderer = plunderer;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (this.plunderer.getRandom().nextInt(reducedTickDelay(STROLL_INTERVAL)) != 0) return false;
        Vec3 target = getStrollTarget();
        if (target == null) return false;
        this.x = target.x;
        this.y = target.y;
        this.z = target.z;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return !this.plunderer.getNavigation().isDone();
    }

    @Override
    public void start() {
        this.plunderer.getNavigation().moveTo(this.x, this.y, this.z, SPEED_MODIFIER);
    }

    @Override
    public void stop() {
        this.plunderer.getNavigation().stop();
    }

    @Nullable
    private Vec3 getStrollTarget() {
        BlockPos home = this.plunderer.getShipHomePos();
        if (home == null) return LandRandomPos.getPos(this.plunderer, HORIZONTAL_RADIUS, VERTICAL_RADIUS);
        double restrict = (double) PlundererAICommon.SHIP_HOME_RESTRICT_RADIUS;
        if (this.plunderer.distanceToSqr(Vec3.atCenterOf(home)) <= restrict * restrict) {
            return LandRandomPos.getPos(this.plunderer, HORIZONTAL_RADIUS, VERTICAL_RADIUS);
        }
        // Outside the settle radius: head toward home rather than wandering further; the navigation resolves this
        // to the best reachable path it can find, same as ReturnToShipGoal does for the farther trigger radius.
        return Vec3.atBottomCenterOf(home);
    }
}
