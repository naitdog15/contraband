// New (DESIGN2 s6.7). Alarmed crew below deck come up to the rally spot (the rung bell, or the Captain's feet). Walking
// uses the ship navigation; when the path does not reach (a deck above) it asks ShipRouteGoal for a climb via
// requestRoute. Priority 5, registered before RestockCannonGoal: preempts Captain/return/stroll goals, melee preempts it.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.weapon.ShadowStep;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.EnumSet;

public class RallyToDeckGoal extends Goal {
    private static final int EVAL_INTERVAL = 20;
    private static final int REPATH_INTERVAL = 40;
    private static final int ROUTE_REQUEST_TICKS = 60;
    private static final int MAX_GOAL_TICKS = 300;
    private static final double BELOW_DECK = 2.5D;
    private static final double ARRIVED_SQR = 4.0D;
    private static final double SPEED = 1.1D;

    private final PlundererEntity mob;
    private long nextEval;
    @Nullable private BlockPos spot;         // cached until the alarm ends
    @Nullable private BlockPos spotRally;    // the rally the cached spot was computed for
    private long spotAlarmUntil;             // ...and the alarm instance (each raise sets a new expiry), so a later ring re-resolves
    private int tickInGoal;

    public RallyToDeckGoal(PlundererEntity mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public boolean canUse() {
        long now = this.mob.level().getGameTime();
        if (now < this.nextEval) return false;
        this.nextEval = now + EVAL_INTERVAL;
        if (!ContrabandConfig.Plunderer.SHIP_ALARM.get() || !this.mob.isAlarmed()) return false;
        if (!this.mob.isAlive() || this.mob.isPassenger() || this.mob.isInWaterOrBubble() || !this.mob.onGround()) return false;
        if (this.mob.getY() >= this.mob.getAlarmDeckY() - BELOW_DECK) return false;   // already on (or above) the deck
        BoundingBox box = this.mob.getAlarmBox();
        if (box == null || !box.isInside(this.mob.blockPosition())) return false;     // ashore or off the ship: nothing to climb
        if (this.mob.getTarget() != null) {
            Path path = this.mob.getNavigation().getPath();
            if (path != null && path.canReach()) return false;   // can reach its target: melee and friends handle it
        }
        return this.resolveSpot() != null;
    }

    /** First standable spot on the rally deck, 2-5 blocks around the rally centre (8 angles); cached per alarm. */
    @Nullable
    private BlockPos resolveSpot() {
        BlockPos rally = this.mob.getAlarmRally();
        if (rally == null || !(this.mob.level() instanceof ServerLevel level)) return null;
        long alarmUntil = this.mob.getAlarmUntil();
        if (this.spot != null && rally.equals(this.spotRally) && alarmUntil == this.spotAlarmUntil) return this.spot;
        this.spot = null;
        this.spotRally = rally;
        this.spotAlarmUntil = alarmUntil;
        int deckY = this.mob.getAlarmDeckY();
        Vec3 centre = Vec3.atCenterOf(rally);
        for (int i = 0; i < 8; i++) {
            double radius = 2.0D + (i % 4);
            double a = i * (Math.PI / 4.0D);
            Vec3 feet = ShadowStep.findStand(level, this.mob, centre.x + Math.cos(a) * radius, deckY, centre.z + Math.sin(a) * radius);
            if (feet != null) {
                this.spot = BlockPos.containing(feet);
                break;
            }
        }
        return this.spot;
    }

    @Override
    public void start() {
        this.tickInGoal = 0;
        this.repath();
    }

    private void repath() {
        if (this.spot == null) return;
        PathNavigation nav = this.mob.getNavigation();
        nav.moveTo(nav.createPath(this.spot, 0), SPEED);
    }

    @Override
    public boolean canContinueToUse() {
        if (!this.mob.isAlarmed() || this.mob.isPassenger() || this.spot == null || this.tickInGoal >= MAX_GOAL_TICKS) return false;
        return this.mob.distanceToSqr(Vec3.atCenterOf(this.spot)) > ARRIVED_SQR;
    }

    @Override
    public void tick() {
        this.tickInGoal++;
        if (this.spot == null) return;
        PathNavigation nav = this.mob.getNavigation();
        if (this.tickInGoal % REPATH_INTERVAL == 0 && this.mob.onGround()) this.repath();
        Path path = nav.getPath();
        boolean stuck = nav.isDone() || (path != null && !path.canReach());
        // The spot is on a deck this path cannot reach: hand the climb to ShipRouteGoal (priority 3 preempts this).
        if (stuck && this.mob.onGround()) this.mob.requestRoute(this.spot, ROUTE_REQUEST_TICKS);
    }

    @Override
    public void stop() {
        // Stop the navigation only: clearing the route request here would erase it the moment ShipRouteGoal preempts
        // this goal (GoalSelector calls stop() first). It expires by itself after its ticks.
        this.mob.getNavigation().stop();
    }
}
