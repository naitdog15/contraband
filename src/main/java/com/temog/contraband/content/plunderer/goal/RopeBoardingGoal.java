// v3 boats lane (owner: "path to rope, dismount from boat and climb rope ... we just don't want them stuck in boats
// permanently"). A boated or swimming crewman goes up its galleon's boarding rope (HullAccess.Rope): sail to the berth,
// dismount, swim into the rope column, scripted hoist (ShipRouteGoal.tickClimb), sideways step onto the deck.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.control.BoatPathNavigation;
import com.temog.contraband.content.plunderer.nav.HullAccess;
import com.temog.contraband.content.plunderer.nav.HullAccess.Rope;
import com.temog.contraband.core.cannon.CannonClaimManager;
import com.temog.contraband.core.cannon.CannonMount;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.EnumSet;

/**
 * Priority 1, registered before BoardBoatGoal / SummonBoatGoal: a boated or swimming crewman whose target is on the
 * galleon, whose ship raised the alarm, or who has idled in a boat, sails to the boarding rope's berth, leaves the boat
 * and climbs. Flags MOVE and LOOK, not JUMP: FloatGoal (0) holds JUMP and must keep bobbing the swimmer. One climber per
 * rope at a time (CannonClaimManager lease). The Plunderlord is excluded at runtime.
 */
public class RopeBoardingGoal extends Goal {
    private static final int EVAL_INTERVAL = 20;
    private static final int COMBAT_BOARD_DELAY = 40;
    private static final int IDLE_BOARD_TICKS_DECK_HOME = 100;   // a crewman who left the deck comes back after 5 s
    private static final int IDLE_SHORE_TICKS = 1200;            // no galleon to board: sail ashore after 60 s idle
    private static final double SAIL_RADIUS = 64.0D;
    private static final double SWIM_RADIUS = 24.0D;
    private static final double BERTH_ARRIVE = 3.0D;             // boat this close to the rope column: leave it
    private static final double SWIM_HANDOFF = 12.0D;            // a stalled sail this close finishes by swimming
    private static final int SAIL_REPATH = 40;
    private static final int SAIL_PROGRESS = 60;
    private static final int SAIL_GIVE_UP = 1200;
    private static final int SWIM_REPATH = 20;
    private static final int SWIM_TIMEOUT_BASE = 150;            // plus SWIM_TIMEOUT_PER_BLOCK per block swum (about 2 blocks/s)
    private static final int SWIM_TIMEOUT_PER_BLOCK = 10;
    private static final int STRANDED_SWIM_TICKS = 400;          // swimming this long with no boat to chase in: go up the rope
    private static final double FINAL_APPROACH = 2.5D;
    private static final double PLACE_RADIUS = 2.5D;
    private static final int WAIT_TIMEOUT = 200;
    private static final int PASSENGER_WAIT = 600;
    private static final double CLIMB_SPEED = 0.2D;             // exactly vanilla ladder speed
    private static final double CENTRE_MAX_STEP = 0.1D;
    private static final double ENTER_RADIUS = 0.8D;             // centre this close to the rope = the box overlaps it
    private static final double CENTRED = 0.25D;
    private static final double EXIT_SPEED = 0.15D;
    private static final int EXIT_TIMEOUT = 20;
    private static final double OVER_SHAFT = 0.8D;
    private static final double EXIT_ENTER_BELOW = 0.1D;         // the climb hands over to EXIT this far under the exit floor
    private static final double EXIT_LIFT = 0.1D;                // EXIT's upward push until the feet clear the exit floor
    private static final int LOCKOUT_WHILE_BOARDING = 40;        // renewed every tick
    private static final int POST_CLIMB_LOCKOUT = 200;
    private static final int ROPE_BLOCK_TICKS = 400;
    private static final int MAX_FAILS = 3;
    private static final int GIVE_UP_TICKS = 2400;

    private enum Phase { SAIL, WAIT_IN_BOAT, DISMOUNT, SWIM, WAIT_AT_ROPE, CLIMB, EXIT }

    private final PlundererEntity mob;

    @Nullable private Rope rope;
    @Nullable private StructureStart ship;
    @Nullable private CannonMount.Id ropeId;
    private Phase phase = Phase.SAIL;
    private Phase startPhase = Phase.SAIL;   // decided by canUse (a passenger may start waiting or dismounting)
    private int phaseTicks;
    private int nextRepath;
    private int swimLimit;
    private long nextEval;
    private long aboardSince = -1L;
    private double bestDist;
    private long progressAt;
    private boolean done;
    private boolean failed;
    private boolean abort;       // gave up without blaming the rope (no block, no fail count)

    // Kept across stop(), like ShipRouteGoal.
    private final Long2LongOpenHashMap blocked = new Long2LongOpenHashMap();   // rope column.asLong() -> until tick
    private int failCount;
    private long giveUpUntil;

    private static final int URGENT_EVAL_INTERVAL = 5;
    private final boolean urgent;

    /** Ordinary instance (register at priority 2). */
    public RopeBoardingGoal(PlundererEntity mob) {
        this(mob, false);
    }

    /**
     * @param urgent true for the priority-1 instance (SEAS crew, alarm struck or own line of sight to a target aboard).
     *               The two instances keep separate blocked/failCount/giveUp state (acceptable: each learns its own failures).
     */
    public RopeBoardingGoal(PlundererEntity mob, boolean urgent) {
        this.mob = mob;
        this.urgent = urgent;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public boolean canUse() {
        if (this.mob.isRifleTaskActive()) return false;   // exclusive gunner rifle task
        if (!ContrabandConfig.Plunderer.BOAT_BOARDING.get()) return false;
        PlundererEntity p = this.mob;
        if (!p.isAlive() || !p.usesCrewBoatAi() || !(p.level() instanceof ServerLevel sl)) return false;
        long now = sl.getGameTime();
        boolean seaToShip = false;   // true only for the urgent instance when its gate (alarm struck, or own line of sight) holds
        if (this.urgent) {
            // Urgent instance (priority 1): only a SEAS crewman, only on a struck alarm or own sight of a target on the galleon.
            if (p.getZone() != PlundererZones.PlundererZone.SEAS) return false;
            if (now < this.nextEval) return false;
            this.nextEval = now + URGENT_EVAL_INTERVAL;
            if (now < this.giveUpUntil) return false;
            StructureStart us = p.getBoardingShip();
            boolean alarmStruck = us != null && p.isBellAlarmed()
                    && !p.hasBoatChaseRequest()
                    && !(p.getTarget() != null && p.getTarget().isAlive() && PlundererAICommon.isAtSea(p.getTarget())) && p.getAlarmBox() != null
                    && p.getAlarmBox().intersects(us.getBoundingBox());
            LivingEntity ut = p.getTarget();
            boolean sighted = !alarmStruck && ut != null && ut.isAlive() && p.hasLineOfSight(ut)
                    && p.getTargetZone(ut) == PlundererZones.PlundererZone.ABOARD;
            if (!alarmStruck && !sighted) return false;
            seaToShip = true;
        } else {
            // Ordinary instance (priority 2): yields while the urgent one is climbing.
            if (p.isBoardingRope()) return false;
            if (now < this.nextEval) return false;
            this.nextEval = now + EVAL_INTERVAL + p.getRandom().nextInt(5);   // jitter: a crew never evaluates in lockstep
            if (now < this.giveUpUntil) return false;
        }

        Entity vehicle = p.getVehicle();
        boolean riding = vehicle instanceof Boat;
        boolean swimming = !p.isPassenger() && p.isInWater();
        if (!riding && !swimming) { this.aboardSince = -1L; return false; }
        Boat boat = riding ? (Boat) vehicle : null;
        // AbandonShipGoal's SB1 valve owns a player's boat; a restocking cannon boat finishes its trip first
        if (boat != null && (boat.getControllingPassenger() instanceof Player || p.isRestockingBoat())) return false;
        boolean controlling = boat != null && p.getControlledVehicle() == boat;
        boolean canSail = controlling && ContrabandConfig.Plunderer.USE_BOATS.get();

        StructureStart ship = p.getBoardingShip();
        BoundingBox box = ship != null ? ship.getBoundingBox() : null;
        LivingEntity target = p.getTarget();
        boolean targetLive = target != null && target.isAlive();

        // Let water-contact boat acquisition run first unless the target is already aboard.
        if ((!seaToShip || p.isBellAlarmed()) && !riding && PlundererAICommon.needsSeaBoat(p) && !p.isBoatLockedOut()
                && ContrabandConfig.Plunderer.USE_BOATS.get()
                && (PlundererAICommon.canUseReserveBoat(p)
                    || BoardBoatGoal.findNearestBoardableBoat(p, BoardBoatGoal.CHASE_SEARCH_RADIUS, false) != null)) return false;

        // COMBAT: the target stands on the galleon (not in the water around it) for a moment.
        boolean combat = targetLive && box != null && box.isInside(target.blockPosition())
                && !PlundererAICommon.isAtSea(target) && !target.isInWater();
        if (combat) {
            if (this.aboardSince < 0L) this.aboardSince = now;
        } else {
            this.aboardSince = -1L;
        }
        boolean combatReady = seaToShip || (combat && now - this.aboardSince >= COMBAT_BOARD_DELAY);
        // ALARM: this ship's alarm is up. Not for a crewman out on a sea chase: the alarm must not recall a live boat chase.
        boolean alarm = box != null && p.isAlarmed() && p.getAlarmBox() != null && p.getAlarmBox().intersects(box)
                && !p.hasBoatChaseRequest() && !(targetLive && PlundererAICommon.isAtSea(target));
        // IDLE
        boolean idle;
        if (riding) {
            boolean homeInWater = p.getShipHomePos() == null || p.isHomeAtSea();
            int seconds = ContrabandConfig.Plunderer.BOAT_IDLE_BOARD_SECONDS.get();
            // config 0 turns the idle trigger off for boat-spawned crew only; a crewman who left the deck always comes back
            boolean idleEnabled = !homeInWater || seconds > 0;
            int idleDelay = homeInWater ? seconds * 20 : IDLE_BOARD_TICKS_DECK_HOME;
            idle = (PlundererAICommon.isShipBoundCrew(p) && p.getZone() == PlundererZones.PlundererZone.SEAS
                    && !PlundererAICommon.seaChaseHolds(p))
                    || (idleEnabled && !targetLive && p.getBoatIdleTicks() >= idleDelay);
        } else {
            // a swimmer: no sea target to chase, or stranded a long time with no boat to chase in
            boolean stranded = p.getInWaterTicks() >= STRANDED_SWIM_TICKS && !PlundererAICommon.canUseReserveBoat(p);
            idle = (PlundererAICommon.isShipBoundCrew(p) && p.getZone() == PlundererZones.PlundererZone.SEAS
                    && !PlundererAICommon.canUseReserveBoat(p) && !PlundererAICommon.seaChaseHolds(p))
                    || (!p.hasBoatChaseRequest() && (!targetLive || !PlundererAICommon.isAtSea(target) || stranded));
        }

        // No galleon resolved (homed or not): its home is just a spot at sea, so the backstop sails ashore instead.
        if (ship == null) {
            if (!seaToShip && canSail && !targetLive) this.tryShoreBackstop(sl, p, boat);
            return false;
        }
        if (!combatReady && !alarm && !idle) return false;

        // Nearest usable, unblocked rope in range.
        double radius = canSail ? SAIL_RADIUS : SWIM_RADIUS;
        Rope best = null;
        double bestSq = radius * radius;
        for (Rope r : HullAccess.ropes(sl, ship)) {
            if (this.isBlocked(r.column(), now)) continue;
            double dx = r.centreX() - p.getX(), dz = r.centreZ() - p.getZ();
            double sq = dx * dx + dz * dz;
            if (sq >= bestSq || !HullAccess.isRopeStillUsable(sl, r)) continue;
            best = r;
            bestSq = sq;
        }
        if (best == null) {
            // a homed crew whose ship has no usable rope stays moored; a homeless rider sails ashore
            if (!seaToShip && idle && riding && canSail && p.getShipHomePos() == null) this.tryShoreBackstop(sl, p, boat);
            return false;
        }

        // A passenger leaves with its boat, or waits for its driver to sail to the rope, or swims if the rope is near.
        Phase initial = Phase.SAIL;
        if (riding && !controlling) {
            double d = Math.hypot(best.centreX() - boat.getX(), best.centreZ() - boat.getZ());
            LivingEntity driver = boat.getControllingPassenger();
            if (d <= BERTH_ARRIVE) initial = Phase.DISMOUNT;
            else if (driver instanceof PlundererEntity dp && dp.isBoardingRope()) initial = Phase.WAIT_IN_BOAT;
            else if (bestSq <= SWIM_RADIUS * SWIM_RADIUS) initial = Phase.DISMOUNT;
            else return false;
        } else if (riding && !canSail) {
            initial = Phase.DISMOUNT;   // use_boats off: it cannot steer, so it swims (best is within SWIM_RADIUS)
        } else if (!riding) {
            initial = Phase.SWIM;
        }
        this.rope = best;
        this.ship = ship;
        this.ropeId = CannonMount.Id.ofBlock(sl, best.column());
        this.startPhase = initial;
        return true;
    }

    /** Shore backstop: queues SummonBoatGoal's resumable shore trip for a boat driver with no galleon to board. */
    private void tryShoreBackstop(ServerLevel sl, PlundererEntity p, @Nullable Boat boat) {
        if (PlundererAICommon.isShipBoundCrew(p) || boat == null || p.getBoatIdleTicks() < IDLE_SHORE_TICKS || p.hasPendingShoreTrip()) return;
        BlockPos berth = SummonBoatGoal.findLandingBerth(sl, boat.blockPosition(), 48);
        if (berth != null) p.setPendingShoreTrip(berth);
    }

    @Override
    public boolean canContinueToUse() {
        if (this.mob.isRifleTaskActive()) return false;   // exclusive gunner rifle task
        if (this.done || this.failed || this.abort || this.rope == null) return false;
        if (!this.mob.isAlive() || !ContrabandConfig.Plunderer.BOAT_BOARDING.get()) return false;
        return switch (this.phase) {
            case CLIMB, EXIT, DISMOUNT -> true;   // a climb in progress always finishes (ShipRouteGoal's rule); DISMOUNT starts from a seat
            case SAIL, WAIT_IN_BOAT -> this.mob.getVehicle() instanceof Boat;
            default -> !this.mob.isPassenger();   // SWIM, WAIT_AT_ROPE
        };
    }

    @Override
    public boolean isInterruptable() {
        return this.phase != Phase.CLIMB && this.phase != Phase.EXIT;
    }

    @Override
    public void start() {
        long now = this.mob.level().getGameTime();
        this.mob.setBoardingRope(true);
        this.mob.lockOutBoats(LOCKOUT_WHILE_BOARDING);
        this.done = false;
        this.failed = false;
        this.abort = false;
        this.phaseTicks = 0;
        this.nextRepath = 0;
        this.phase = this.startPhase;
        Rope r = this.rope;
        this.bestDist = r == null ? 0.0D : this.hDist(this.mob.getX(), this.mob.getZ(), r);
        this.progressAt = now + SAIL_PROGRESS;
        if (this.phase == Phase.SWIM) this.swimLimit = this.swimLimitFor();
    }

    @Override
    public void stop() {
        this.mob.getNavigation().stop();
        if (this.ropeId != null) CannonClaimManager.release(this.ropeId, this.mob);
        this.mob.setBoardingRope(false);
        long now = this.mob.level().getGameTime();
        if (this.failed && this.rope != null) {
            this.block(this.rope.column(), now + ROPE_BLOCK_TICKS);
            if (++this.failCount >= MAX_FAILS) {
                this.giveUpUntil = now + GIVE_UP_TICKS;
                this.failCount = 0;
                if (this.ship != null && this.mob.level() instanceof ServerLevel sl) HullAccess.invalidate(sl, this.ship);
            }
        }
        this.rope = null;
        this.ship = null;
        this.ropeId = null;
        this.done = false;
        this.failed = false;
        this.abort = false;
    }

    @Override
    public void tick() {
        Rope r = this.rope;
        if (r == null || this.done || this.failed || this.abort) return;
        this.phaseTicks++;
        this.mob.lockOutBoats(LOCKOUT_WHILE_BOARDING);
        switch (this.phase) {
            case SAIL -> this.tickSail(r);
            case WAIT_IN_BOAT -> this.tickWaitInBoat(r);
            case DISMOUNT -> this.tickDismount(r);
            case SWIM -> this.tickSwim(r);
            case WAIT_AT_ROPE -> this.tickWaitAtRope(r);
            case CLIMB -> this.tickClimb(r);
            case EXIT -> this.tickExit(r);
        }
    }

    // ---- SAIL: the boat driver steers to the berth ----

    private void tickSail(Rope r) {
        if (!(this.mob.getControlledVehicle() instanceof Boat boat)) { this.enter(Phase.DISMOUNT); return; }   // lost the helm
        if (this.phaseTicks > SAIL_GIVE_UP) { this.failed = true; return; }
        // Astra C8 (see SummonBoatGoal): the navigation is only swapped in customServerAiStep, after this tick.
        if (!(this.mob.getNavigation() instanceof BoatPathNavigation)) {
            // use_boats switched off mid-sail: the land navigation is back and will never be swapped out, so swim from here
            if (!ContrabandConfig.Plunderer.USE_BOATS.get()) this.enter(Phase.DISMOUNT);
            return;
        }
        double d = this.hDist(boat.getX(), boat.getZ(), r);
        if (d <= BERTH_ARRIVE) { this.enter(Phase.DISMOUNT); return; }
        PathNavigation nav = this.mob.getNavigation();
        if (this.phaseTicks >= this.nextRepath) {
            BlockPos berth = r.berth();
            boolean pathed = nav.moveTo(berth.getX() + 0.5D, berth.getY(), berth.getZ() + 0.5D, 1.0D);
            this.nextRepath = this.phaseTicks + (pathed ? SAIL_REPATH : SAIL_REPATH / 2);
        }
        this.mob.getLookControl().setLookAt(r.centreX(), r.bottomY() + 1.0D, r.centreZ());
        long now = this.mob.level().getGameTime();
        if (now >= this.progressAt) {
            // The fallback for a partial path, a 2x2 hull node that cannot reach the berth, or water that sits higher than the sea.
            if (this.bestDist - d < 1.0D) {
                if (d <= SWIM_HANDOFF) { this.enter(Phase.DISMOUNT); return; }
                this.failed = true;
                return;
            }
            this.bestDist = d;
            this.progressAt = now + SAIL_PROGRESS;
        }
    }

    // ---- WAIT_IN_BOAT: a passenger rides along until its driver reaches the rope ----

    private void tickWaitInBoat(Rope r) {
        if (!(this.mob.getVehicle() instanceof Boat boat)) { this.enter(Phase.SWIM); return; }
        if (this.hDist(boat.getX(), boat.getZ(), r) <= BERTH_ARRIVE) { this.enter(Phase.DISMOUNT); return; }
        LivingEntity driver = boat.getControllingPassenger();
        if (!(driver instanceof PlundererEntity dp && dp != this.mob && dp.isBoardingRope())) {
            // the driver stopped (or left): swim from here if the rope is close, else give up without blaming the rope
            if (this.hDist(this.mob.getX(), this.mob.getZ(), r) <= SWIM_RADIUS) this.enter(Phase.DISMOUNT);
            else this.abort = true;
            return;
        }
        this.mob.getLookControl().setLookAt(r.centreX(), r.bottomY() + 1.0D, r.centreZ());
        if (this.phaseTicks > PASSENGER_WAIT) this.abort = true;
    }

    // ---- DISMOUNT: leave the boat; step straight into the rope column when it is within reach ----

    private void tickDismount(Rope r) {
        if (this.mob.getVehicle() != null) {
            if (this.mob.getVehicle() instanceof Boat boat && this.mob.getControlledVehicle() == boat) SeatedMeleeGoal.haltBoat(boat);
            var vehicle = this.mob.getVehicle();
            this.mob.stopRiding();
            this.mob.stowOwnedBoat(vehicle);
        }
        // Drops pending shore trips and the rescue return, and swaps the land navigation back in at once.
        this.mob.clearBoatTripState(LOCKOUT_WHILE_BOARDING);
        if (this.hDist(this.mob.getX(), this.mob.getZ(), r) <= PLACE_RADIUS) {
            // Vanilla's dismount already teleports to a dismount spot; this only picks the rope as the spot. A rope has
            // no collision for a living entity, so its cell is free when nothing else is there.
            AABB box = this.mob.getDimensions(this.mob.getPose()).makeBoundingBox(r.centreX(), r.bottomY(), r.centreZ());
            if (this.mob.level().noCollision(this.mob, box)) this.mob.dismountTo(r.centreX(), r.bottomY(), r.centreZ());
        }
        this.enter(Phase.SWIM);
    }

    // ---- SWIM: tread water to the rope column ----

    private void tickSwim(Rope r) {
        if (this.mob.isPassenger()) { this.failed = true; return; }   // got back in a boat
        double h = this.hDist(this.mob.getX(), this.mob.getZ(), r);
        PathNavigation nav = this.mob.getNavigation();
        this.mob.getLookControl().setLookAt(r.centreX(), r.bottomY() + 1.0D, r.centreZ());
        if (h <= ENTER_RADIUS && Math.abs(this.mob.getY() - r.bottomY()) <= 1.5D) {
            if (this.ropeId != null && CannonClaimManager.tryClaim(this.ropeId, this.mob)) {
                if (this.mob.level() instanceof ServerLevel sl && HullAccess.isRopeStillUsable(sl, r)) this.enter(Phase.CLIMB);
                else this.failed = true;
            } else {
                this.enter(Phase.WAIT_AT_ROPE);
            }
            return;
        }
        if (h <= FINAL_APPROACH) {
            nav.stop();
            this.mob.getMoveControl().setWantedPosition(r.centreX(), this.mob.getY(), r.centreZ(), 1.0D);
            if (h <= 1.2D) {
                // the ShipRouteGoal centring step: nudge the last stretch so the box lands on the rope cell
                Vec3 v = this.mob.getDeltaMovement();
                double dx = Mth.clamp((r.centreX() - this.mob.getX()) * 0.5D, -CENTRE_MAX_STEP, CENTRE_MAX_STEP);
                double dz = Mth.clamp((r.centreZ() - this.mob.getZ()) * 0.5D, -CENTRE_MAX_STEP, CENTRE_MAX_STEP);
                this.mob.setDeltaMovement(dx, v.y, dz);
            }
        } else if (this.phaseTicks >= this.nextRepath) {
            // Ground navigation swims; target the berth water cell, not the rope cell.
            this.nextRepath = this.phaseTicks + SWIM_REPATH;
            BlockPos berth = r.berth();
            nav.moveTo(berth.getX() + 0.5D, berth.getY(), berth.getZ() + 0.5D, 1.0D);
        }
        if (this.phaseTicks > this.swimLimit) this.failed = true;
    }

    // ---- WAIT_AT_ROPE: another crewman is climbing; tread water and retry the claim ----

    private void tickWaitAtRope(Rope r) {
        if (this.mob.isPassenger()) { this.failed = true; return; }
        this.mob.getNavigation().stop();
        this.mob.getLookControl().setLookAt(r.centreX(), r.bottomY() + 1.0D, r.centreZ());
        if (this.ropeId != null && CannonClaimManager.tryClaim(this.ropeId, this.mob)) { this.enter(Phase.SWIM); return; }
        if (this.phaseTicks > WAIT_TIMEOUT) this.abort = true;   // not the rope's fault: no block
    }

    // ---- CLIMB / EXIT: ShipRouteGoal's scripted hoist, with the exit beside the column ----

    private void tickClimb(Rope r) {
        int exitY = r.exit().getY();
        if (this.phaseTicks > 20 + 6 * (exitY - r.bottomY()) || this.mob.getY() < r.bottomY() - 1.5D) { this.failed = true; return; }
        if (this.ropeId == null || !CannonClaimManager.tryClaim(this.ropeId, this.mob)) { this.failed = true; return; }   // lost the lease
        double ox = r.centreX() - this.mob.getX();
        double oz = r.centreZ() - this.mob.getZ();
        double dx = Mth.clamp(ox * 0.5D, -CENTRE_MAX_STEP, CENTRE_MAX_STEP);
        double dz = Mth.clamp(oz * 0.5D, -CENTRE_MAX_STEP, CENTRE_MAX_STEP);
        Vec3 v = this.mob.getDeltaMovement();
        if (Math.hypot(ox, oz) > CENTRED) {
            this.mob.setDeltaMovement(dx, Math.min(v.y, 0.0D), dz);   // centre first, never rise off-centre
        } else {
            // Goal ticks run in serverAiStep, before travel() in the same aiStep, so this moves the mob this tick.
            // Set every tick: FloatGoal and water drag would otherwise bob it.
            this.mob.setDeltaMovement(dx, CLIMB_SPEED, dz);
        }
        this.mob.resetFallDistance();
        this.mob.getLookControl().setLookAt(r.centreX(), this.mob.getEyeY() + 1.0D, r.centreZ());
        if (this.phaseTicks % 6 == 0) {
            // the climbed block's own step sound: Supplementaries rope sounds like rope, a ladder like a ladder
            BlockState st = this.mob.level().getBlockState(this.mob.blockPosition());
            SoundEvent step = st.isAir() ? SoundEvents.LADDER_STEP : st.getSoundType().getStepSound();
            float pitch = st.isAir() ? 1.0F : st.getSoundType().getPitch();
            this.mob.level().playSound(null, this.mob.getX(), this.mob.getY(), this.mob.getZ(), step, SoundSource.HOSTILE, 0.5F, pitch);
        }
        // Not exitY + 0.05 as in ShipRouteGoal: the exit sits BESIDE the column and only two cells of the column are
        // guaranteed open, so a rope under a pulley caps the head (1.95 tall) at about exitY + 0.05; EXIT lifts the rest.
        if (this.mob.getY() >= exitY - EXIT_ENTER_BELOW) this.enter(Phase.EXIT);
    }

    private void tickExit(Rope r) {
        int exitY = r.exit().getY();
        if (this.phaseTicks > EXIT_TIMEOUT || this.mob.getY() < exitY - 2.0D) { this.failed = true; return; }
        double ex = r.exit().getX() + 0.5D, ez = r.exit().getZ() + 0.5D;
        double hx = ex - this.mob.getX(), hz = ez - this.mob.getZ();
        double h = Math.hypot(hx, hz);
        double scale = h > 1.0E-4D ? Math.min(EXIT_SPEED, h) / h : 0.0D;
        double vy = this.mob.getDeltaMovement().y;
        if (this.hDist(this.mob.getX(), this.mob.getZ(), r) <= OVER_SHAFT) {
            // still over the shaft: hold it up so it cannot drop back down, and lift the feet clear of the exit floor
            // (a step-up needs ground contact, which a climber in a shaft does not have)
            vy = this.mob.getY() < exitY + 0.02D ? Math.max(vy, EXIT_LIFT) : Math.max(vy, 0.0D);
            this.mob.resetFallDistance();
        }
        this.mob.setDeltaMovement(hx * scale, vy, hz * scale);
        this.mob.getMoveControl().setWantedPosition(ex, exitY, ez, 1.0D);
        this.mob.getLookControl().setLookAt(ex, exitY + 1.0D, ez);
        if (this.mob.onGround() && h <= 0.6D && this.mob.getY() >= exitY - 0.5D) this.onSuccess(r);
    }

    private void onSuccess(Rope r) {
        this.done = true;
        if (this.ropeId != null) CannonClaimManager.release(this.ropeId, this.mob);
        this.mob.lockOutBoats(POST_CLIMB_LOCKOUT);
        this.mob.clearRescueReturn();
        this.mob.clearPendingShoreTrip();
        // Re-home a boat-spawned or homeless crewman to the deck, so it stays deck crew (and ShipAlarm still counts it).
        if (this.mob.getShipHomePos() == null || this.mob.isHomeAtSea()) this.mob.setShipHome(r.exit());
        this.failCount = 0;
    }

    // ---- helpers ----

    private void enter(Phase next) {
        this.phase = next;
        this.phaseTicks = 0;
        this.nextRepath = 0;
        if (next == Phase.SWIM) this.swimLimit = this.swimLimitFor();
    }

    /** Swim budget: a flat part plus time for the distance (a swimmer makes about 2 blocks a second). */
    private int swimLimitFor() {
        Rope r = this.rope;
        if (r == null) return SWIM_TIMEOUT_BASE;
        return SWIM_TIMEOUT_BASE + (int) (SWIM_TIMEOUT_PER_BLOCK * this.hDist(this.mob.getX(), this.mob.getZ(), r));
    }

    private double hDist(double x, double z, Rope r) {
        return Math.hypot(r.centreX() - x, r.centreZ() - z);
    }

    private void block(BlockPos column, long until) {
        long key = column.asLong();
        if (until > this.blocked.getOrDefault(key, Long.MIN_VALUE)) this.blocked.put(key, until);
    }

    private boolean isBlocked(BlockPos column, long now) {
        long key = column.asLong();
        long until = this.blocked.getOrDefault(key, Long.MIN_VALUE);
        if (until == Long.MIN_VALUE) return false;
        if (now < until) return true;
        this.blocked.remove(key);
        return false;
    }
}
