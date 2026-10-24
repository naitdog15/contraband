// New goal, no upstream equivalent (Supplementaries 3.9.9 PlundererEntity/PlundererAICommon has no home/restriction
// concept at all: verified by full read of both files plus a grep for restrictTo|hasRestriction|homePos|anchor across
// the upstream entities package, zero hits). PlundererEntity#setShipHome (shared-file edit) records the home position
// this goal reads; the idle-wandering homeward bias lives in HomeAwareRandomStrollGoal (priority 8, below this goal),
// and this goal is the directed fallback that drags a plunderer back once it has strayed past the trigger radius.
//
// Astra corrections C2/C3 (docs/impl/plunderer-ai-tidy/, 2026-09-27), applied here:
// - C2: a single moveTo() call straight to a home that can be 48+ blocks away is not reliable. The mob's own
//   FOLLOW_RANGE attribute (18 as of the combat switch, was 12; PlundererEntity#createAttributes) bounds the
//   pathfinder's search budget
//   (PathNavigation#createPath reads Attributes.FOLLOW_RANGE, not any goal's own follow-distance override), so a
//   single request can silently fail or land on only a partial best-effort path; treating navigation.isDone() as
//   "arrived" is wrong (it also becomes true on failure or on reaching a dead-end partial path). Fixed with a
//   persistent "returning" flag that survives until the settle radius is reached, plus periodic repathing (shorter
//   retry delay after a failed pathing attempt) instead of one shot-and-forget moveTo call.
// - C3: boat-crew plunderers are passengers while driving, so the old canUse/canContinueToUse (which rejected every
//   passenger) never engaged for them. Now only a passenger that is NOT controlling a Boat is rejected; a controlling
//   boat passenger returns through the boat's own navigation, which PlundererEntity#updateBoatControls already swaps
//   this.navigation to whenever driving (see PlundererEntity#customServerAiStep), so getNavigation().moveTo(...)
//   below transparently drives the boat back via BoatPathNavigation. Home stays the fixed worldgen launch position
//   recorded once by SpawnEntityWithPassengersFeature; it is never updated to the boat's current position.
//
// Astra reserve-boat review C4 (docs/impl/cannon-restock/, 2026-09-27): a crew member that mounts its reserve boat
// (SummonBoatGoal) can already be well inside the 48/24-block trigger/restrict radii below and still be stranded in
// open water beside the galleon, so the ordinary radii never engaged this goal for it. PlundererEntity#requestRescueReturn
// now overrides both radii while set, driving all the way in to PlundererAICommon.SHIP_HOME_RESCUE_DOCK_RADIUS before
// clearing itself; the 48/24 radii are unchanged for ordinary roaming returns.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.nav.HullAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Low-priority goal (suggested goalSelector priority 7, between IAmTheCaptainGoal(6) and HomeAwareRandomStrollGoal(8)):
 * once a structure-spawned plunderer strays more than {@link PlundererAICommon#SHIP_HOME_RETURN_TRIGGER_RADIUS}
 * blocks from its recorded ship-home position, repeatedly paths back at normal speed until it settles back inside
 * {@link PlundererAICommon#SHIP_HOME_RESTRICT_RADIUS} blocks. No-ops entirely for plunderers with no recorded home
 * (spawn egg / spawner / command).
 */
public class ReturnToShipGoal extends Goal {
    private static final double SPEED_MODIFIER = 1.0D;
    // C2: re-issue the path periodically rather than once; retry sooner after a failed/partial attempt.
    private static final int REPATH_INTERVAL = 100;
    private static final int RETRY_DELAY_ON_FAIL = 40;

    private final PlundererEntity plunderer;
    // C2: sticky "still heading home" state; set on trigger, cleared only once inside the settle radius (or the
    // vehicle/home preconditions stop holding), so a mid-return combat interruption doesn't reset progress back to
    // requiring a fresh >trigger-radius reading before resuming.
    private boolean returning;
    private int ticksUntilRepath;

    public ReturnToShipGoal(PlundererEntity plunderer) {
        this.plunderer = plunderer;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (isBlockedByVehicle() || (this.plunderer.getTarget() != null && !isSeaReturn())) return false;
        BlockPos home = shipHome();
        if (home == null) {
            this.returning = false;
            this.plunderer.clearRescueReturn();
            return false;
        }
        // Astra reserve-boat review C4: a rescue return (just mounted a reserve boat, SummonBoatGoal) engages
        // immediately regardless of the ordinary trigger/restrict radii below - it can start well inside them and
        // still be stranded in open water beside the galleon.
        if (isSeaReturn()) this.plunderer.requestRescueReturn();
        if (this.plunderer.isRescueReturnRequested()) {
            this.returning = true;
            return true;
        }
        if (!this.returning) {
            if (!isFartherThan(home, PlundererAICommon.SHIP_HOME_RETURN_TRIGGER_RADIUS)) return false;
        } else if (!isFartherThan(home, PlundererAICommon.SHIP_HOME_RESTRICT_RADIUS)) {
            this.returning = false;
            return false;
        }
        this.returning = true;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        if (isBlockedByVehicle()) {
            this.returning = false;
            return false;
        }
        // Reachable combat stops this goal, but does NOT clear `returning`: once the target clears,
        // canUse() above resumes the walk home without needing to re-cross the outer trigger radius.
        if (this.plunderer.getTarget() != null && !isSeaReturn()) return false;
        BlockPos home = shipHome();
        if (home == null) {
            this.returning = false;
            this.plunderer.clearRescueReturn();
            return false;
        }
        // Astra reserve-boat review C4: a rescue return holds until the tighter dock radius, ignoring the ordinary
        // restrict radius (which can still be open water for a plunderer that only just got a boat under it).
        if (isSeaReturn()) this.plunderer.requestRescueReturn();
        if (this.plunderer.isRescueReturnRequested()) {
            if (!isFartherThan(returnDestination(home), PlundererAICommon.SHIP_HOME_RESCUE_DOCK_RADIUS)) {
                this.plunderer.clearRescueReturn();
                this.returning = false;
                return false;
            }
            return true;
        }
        if (!isFartherThan(home, PlundererAICommon.SHIP_HOME_RESTRICT_RADIUS)) {
            this.returning = false;
            return false;
        }
        return true;
    }

    @Override
    public void start() {
        this.ticksUntilRepath = 0; // path immediately on the first tick() call
    }

    @Override
    public void stop() {
        this.plunderer.getNavigation().stop();
        // `returning` is deliberately left as-is: canUse() reads it to resume without re-triggering on the outer
        // radius if this goal was merely interrupted (e.g. a target appeared) rather than having reached home.
    }

    @Override
    public void tick() {
        if (this.ticksUntilRepath > 0) {
            this.ticksUntilRepath--;
            if (!this.plunderer.getNavigation().isDone()) return;
        }
        repath();
    }

    private void repath() {
        BlockPos home = shipHome();
        if (home == null) return;
        home = returnDestination(home);
        boolean pathed = this.plunderer.getNavigation()
                .moveTo(home.getX() + 0.5D, home.getY(), home.getZ() + 0.5D, SPEED_MODIFIER);
        if (!pathed && isSeaReturn() && !this.plunderer.isPassenger()) {
            this.plunderer.getMoveControl().setWantedPosition(home.getX() + 0.5D, this.plunderer.getY(),
                    home.getZ() + 0.5D, SPEED_MODIFIER);
        }
        this.ticksUntilRepath = pathed ? REPATH_INTERVAL : RETRY_DELAY_ON_FAIL;
    }

    private BlockPos shipHome() {
        BlockPos home = this.plunderer.getShipHomePos();
        if (home != null || !PlundererAICommon.isShipBoundCrew(this.plunderer)) return home;
        var ship = this.plunderer.getBoardingShip();
        return ship == null ? null : ship.getBoundingBox().getCenter();
    }

    private boolean isSeaReturn() {
        return PlundererAICommon.isShipBoundCrew(this.plunderer)
                && this.plunderer.getZone() == PlundererZones.PlundererZone.SEAS
                // a target at sea is a chase (BoatPursuit/melee own it), never a reason to sail home
                && !PlundererAICommon.seaChaseHolds(this.plunderer);
    }

    private BlockPos returnDestination(BlockPos home) {
        if (this.plunderer.getZone() != PlundererZones.PlundererZone.SEAS
                || !(this.plunderer.level() instanceof ServerLevel level)) return home;
        var ship = this.plunderer.getBoardingShip();
        if (ship == null) return home;
        BlockPos best = home;
        double bestDistance = Double.MAX_VALUE;
        for (var rope : HullAccess.ropes(level, ship)) {
            if (!HullAccess.isRopeStillUsable(level, rope)) continue;
            double distance = this.plunderer.distanceToSqr(Vec3.atCenterOf(rope.berth()));
            if (distance < bestDistance) {
                best = rope.berth();
                bestDistance = distance;
            }
        }
        return best;
    }

    /** C3: only a passenger that isn't driving a Boat is blocked; a controlling boat passenger returns by boat. */
    private boolean isBlockedByVehicle() {
        return this.plunderer.isPassenger() && !(this.plunderer.getControlledVehicle() instanceof Boat);
    }

    private boolean isFartherThan(BlockPos home, int radius) {
        return this.plunderer.distanceToSqr(Vec3.atCenterOf(home)) > (double) radius * (double) radius;
    }
}
