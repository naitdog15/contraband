// v3 boats lane (owner: "encourage Plunderers to use boats if target is in the water. A chance base ... depend on how
// quickly the target takes to get to the vicinity"). A deck crewman whose target lingers at sea hops over a rail gap
// into the water (HullAccess.Overboard); a short boat-chase request then makes BoardBoatGoal / SummonBoatGoal put it in
// a boat at once, and BoatPursuitGoal chases.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.PlundererVariant;
import com.temog.contraband.content.plunderer.nav.HullAccess;
import com.temog.contraband.content.plunderer.nav.HullAccess.Overboard;
import com.temog.contraband.content.plunderer.nav.ShipPathNavigation;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

/**
 * Priority 3, registered right after UseCannonBlockGoal (so a cannon start wins a tie): a deck crewman (never a Gunner,
 * a cannon crewman or the Plunderlord) walks to a rail gap above open water, hops over, lands in the sea and is handed a
 * short boat-chase request. The chance rises the longer the target stays at sea without reaching the galleon; a target
 * closing on the ship quickly is met on deck instead. Capped per ship (max_boat_chasers).
 */
public class LaunchBoatGoal extends Goal {
    private static final int EVAL_INTERVAL = 20;
    private static final int GRACE_TICKS = 100;          // nothing happens for 5 s after the target is first seen at sea
    private static final int RAMP_TICKS = 400;           // the chance then rises over 20 s ...
    private static final float MAX_CHANCE = 0.25F;       // ... to this much per check
    private static final double VICINITY = 4.0D;         // within this of the hull box (GALLEON_MARGIN + 2): met on deck, no launch
    private static final double APPROACH_STEP = 1.5D;   // closing this many blocks between checks = rushing the ship
    private static final double MOORED_RADIUS = 10.0D;   // a moored boat this close to the landing counts as "a boat to take"
    private static final int MAX_PROBES = 2;
    private static final int WALK_TIMEOUT = 200;
    private static final int WALK_REPATH = 20;
    private static final double HOP_SPEED = 0.3D;
    private static final double HOP_UP = 0.42D;          // vanilla jump
    private static final double OUT_PUSH = 0.25D;
    private static final double OUT_PUSH_RANGE = 1.4D;
    private static final int FALL_TIMEOUT = 60;
    private static final int SPOT_BLOCK_TICKS = 400;
    private static final int CHASE_REQUEST_TICKS = 200;
    private static final int MAX_SEARCHES_PER_TICK = 4;  // shared by every crew member: bursts are deferred, not dropped

    private enum Phase { WALK, HOP, FALL }

    private final PlundererEntity mob;

    @Nullable private Overboard spot;
    private Phase phase = Phase.WALK;
    private int phaseTicks;
    private int nextRepath;
    private long nextEval;
    private int lastTargetId = -1;
    private double lastTargetDist;
    private boolean done;
    private boolean failed;

    private final Long2LongOpenHashMap blocked = new Long2LongOpenHashMap();   // stand.asLong() -> until tick
    // Probes run on this private navigation (see ShipRouteGoal): createPath records every non-null result as the
    // navigation's targetPos, which would re-route whatever goal is moving the mob now. Lazily created, server side.
    @Nullable private ShipPathNavigation probeNav;

    // Path searches this game tick, over every crew member (main thread only).
    private static long budgetTick = Long.MIN_VALUE;
    private static int budgetUsed;

    public LaunchBoatGoal(PlundererEntity mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    protected boolean prefersRope() { return false; }

    @Override
    public boolean canUse() {
        if (this.mob.isRifleTaskActive()) return false;   // exclusive gunner rifle task
        PlundererEntity p = this.mob;
        if (!ContrabandConfig.Plunderer.LAUNCH_BOATS.get() || !ContrabandConfig.Plunderer.USE_BOATS.get()
                || !ContrabandConfig.Plunderer.HUNT_AT_SEA.get()) return false;
        if (!(p.level() instanceof ServerLevel sl)) return false;
        if (!p.isAlive() || !p.usesCrewBoatAi() || p.getVariant() == PlundererVariant.GUNNER) return false;   // a Gunner shoots from deck
        if (p.isBoatLockedOut() || p.isPassenger() || !p.onGround() || p.isInWater() || p.isBoardingRope()) return false;
        long now = sl.getGameTime();
        if (now < this.nextEval) return false;
        this.nextEval = now + EVAL_INTERVAL + p.getRandom().nextInt(5);   // jitter: a crew never evaluates in lockstep

        if (p.isManningCannon()) return false;   // owner: cannon crews never leave the ship for a boat
        StructureStart ship = p.getCurrentShip();   // only launches from aboard a galleon
        if (ship == null) return false;

        LivingEntity target = p.getTarget();
        if (target == null || !target.isAlive() || !PlundererAICommon.isAtSea(target) || CombatRangePolicy.isAllied(p, target)) {
            this.lastTargetId = -1;
            return false;
        }
        int atSea = p.getSeaChaseTicks();
        if (atSea < GRACE_TICKS) return false;
        if (!p.mayLeaveShipFor(target)) return false;   // owner 2026-10-18: cannon first, fewer leave for a boat target

        if (this.prefersRope()) return false;

        // How quickly is it coming? Closing on the ship fast means it will be on deck soon: meet it there.
        BoundingBox box = ship.getBoundingBox();
        double d = hullDistance(box, target);
        if (d <= VICINITY) {   // already at the hull: it is met on deck, a boat is no use this close
            this.lastTargetId = target.getId();
            this.lastTargetDist = d;
            return false;
        }
        boolean rushing = target.getId() == this.lastTargetId && this.lastTargetDist - d >= APPROACH_STEP;
        this.lastTargetId = target.getId();
        this.lastTargetDist = d;
        if (rushing) return false;

        // Cap: crew already out chasing. Worldgen boat crews (home at sea) do not count.
        AABB zone = AABB.of(box).inflate(PlundererAICommon.SEA_HUNT_LEASH, 8, PlundererAICommon.SEA_HUNT_LEASH);
        int chasers = sl.getEntitiesOfClass(PlundererEntity.class, zone, e -> e != p && e.isAlive() && e.usesCrewBoatAi()
                && (e.isLaunchingBoat() || e.hasBoatChaseRequest() || (e.getVehicle() instanceof Boat && !e.isHomeAtSea()))).size();
        if (chasers >= ContrabandConfig.Plunderer.MAX_BOAT_CHASERS.get()) return false;

        // The roll: the longer the target lingers at sea, the likelier.
        float ramp = Mth.clamp((atSea - GRACE_TICKS) / (float) RAMP_TICKS, 0.0F, 1.0F);
        if (p.getRandom().nextFloat() >= MAX_CHANCE * ramp) return false;

        // A rail gap nearest the target that a path reaches and that has a boat to take.
        List<Overboard> spots = new ArrayList<>();
        for (Overboard s : HullAccess.overboardSpots(sl, ship)) {
            if (!this.isBlocked(s.stand(), now)) spots.add(s);
        }
        spots.sort(Comparator.comparingDouble(s -> {
            double sx = s.landing().getX() + 0.5D - target.getX(), sz = s.landing().getZ() + 0.5D - target.getZ();
            return sx * sx + sz * sz;
        }));
        int probes = 0;
        for (Overboard s : spots) {
            if (probes >= MAX_PROBES) break;
            if (!HullAccess.isOverboardStillOpen(sl, s) || !this.hasBoatFor(sl, s)) continue;
            if (!this.takeSearch(now)) return false;   // over budget: try again in a few ticks, not a failure
            probes++;
            Path path = this.probe().createPath(s.stand(), 0);
            if (path != null && path.canReach()) {
                this.spot = s;
                return true;
            }
            this.block(s.stand(), now + SPOT_BLOCK_TICKS);
        }
        return false;
    }

    /** The reserve boat, or a free moored boat within reach of the landing. */
    private boolean hasBoatFor(ServerLevel sl, Overboard s) {
        if (this.mob.hasUnspentReserveBoat()) return true;
        AABB around = new AABB(s.landing()).inflate(MOORED_RADIUS);
        return !sl.getEntitiesOfClass(Boat.class, around, b -> BoardBoatGoal.isBoardable(this.mob, b, false)).isEmpty();
    }

    @Override
    public void start() {
        this.mob.setLaunchingBoat(true);
        this.phase = Phase.WALK;
        this.phaseTicks = 0;
        this.nextRepath = 0;
        this.done = false;
        this.failed = false;
        Overboard s = this.spot;
        if (s == null) { this.failed = true; return; }
        // The walk uses the LIVE navigation (the probes did not), same pattern as ShipRouteGoal.start.
        Path path = this.mob.getNavigation().createPath(s.stand(), 0);
        if (path == null || !path.canReach()) { this.failed = true; return; }
        this.mob.getNavigation().moveTo(path, 1.2D);
    }

    @Override
    public boolean canContinueToUse() {
        if (this.mob.isRifleTaskActive()) return false;   // exclusive gunner rifle task
        if (this.done || this.failed || this.spot == null || !this.mob.isAlive() || this.mob.isPassenger()) return false;
        if (this.phase != Phase.WALK) return true;   // a jump in progress finishes
        LivingEntity target = this.mob.getTarget();
        if (target == null || !target.isAlive() || !PlundererAICommon.isAtSea(target) || this.mob.isManningCannon()) return false;
        if (!this.mob.mayLeaveShipFor(target)) return false;   // owner 2026-10-18: a gun that frees up mid-walk calls him back
        StructureStart ship = this.mob.getCurrentShip();   // target reached the hull mid-walk: meet it on deck instead
        return ship == null || hullDistance(ship.getBoundingBox(), target) > VICINITY;
    }

    /** Horizontal distance from the target to the ship's box (0 inside it). */
    private static double hullDistance(BoundingBox box, LivingEntity target) {
        double dx = Math.max(Math.max(box.minX() - target.getX(), target.getX() - (box.maxX() + 1)), 0.0D);
        double dz = Math.max(Math.max(box.minZ() - target.getZ(), target.getZ() - (box.maxZ() + 1)), 0.0D);
        return Math.hypot(dx, dz);
    }

    @Override
    public void stop() {
        this.mob.setLaunchingBoat(false);
        if (this.phase == Phase.WALK) this.mob.getNavigation().stop();
        if (this.failed && this.spot != null) {
            this.block(this.spot.stand(), this.mob.level().getGameTime() + SPOT_BLOCK_TICKS);
        }
        this.spot = null;
        this.done = false;
        this.failed = false;
    }

    @Override
    public void tick() {
        Overboard s = this.spot;
        if (s == null || this.done || this.failed) return;
        this.phaseTicks++;
        switch (this.phase) {
            case WALK -> this.tickWalk(s);
            case HOP -> this.tickHop(s);
            case FALL -> this.tickFall(s);
        }
    }

    private void tickWalk(Overboard s) {
        BlockPos stand = s.stand();
        double cx = stand.getX() + 0.5D, cz = stand.getZ() + 0.5D;
        double h = Math.hypot(cx - this.mob.getX(), cz - this.mob.getZ());
        this.mob.getLookControl().setLookAt(s.landing().getX() + 0.5D, s.landing().getY() + 1.0D, s.landing().getZ() + 0.5D);
        if (h <= 0.5D && Math.abs(this.mob.getY() - stand.getY()) <= 0.5D && this.mob.onGround()) {
            this.phase = Phase.HOP;
            this.phaseTicks = 0;
            return;
        }
        if (this.phaseTicks > WALK_TIMEOUT) { this.failed = true; return; }
        PathNavigation nav = this.mob.getNavigation();
        if (nav.isDone()) {
            if (h <= 1.2D) {
                // the path ends a few tenths short of the cell centre: close the last stretch directly
                this.mob.getMoveControl().setWantedPosition(cx, stand.getY(), cz, 1.0D);
            } else if (this.phaseTicks >= this.nextRepath) {
                this.nextRepath = this.phaseTicks + WALK_REPATH;
                nav.moveTo(cx, stand.getY(), cz, 1.2D);
            }
        }
    }

    private void tickHop(Overboard s) {
        this.mob.getNavigation().stop();   // else the path keeps steering it back
        this.mob.getLookControl().setLookAt(s.landing().getX() + 0.5D, s.landing().getY() + 1.0D, s.landing().getZ() + 0.5D);
        Vec3 out = new Vec3(s.out().getStepX(), 0.0D, s.out().getStepZ());
        this.mob.setDeltaMovement(out.x * HOP_SPEED, HOP_UP, out.z * HOP_SPEED);
        this.mob.hasImpulse = true;
        this.phase = Phase.FALL;
        this.phaseTicks = 0;
    }

    private void tickFall(Overboard s) {
        if (this.mob.isInWater()) {
            this.onSuccess(s);
            return;
        }
        if ((this.mob.onGround() && this.phaseTicks > 5) || this.phaseTicks > FALL_TIMEOUT) { this.failed = true; return; }   // landed on something
        double cx = s.stand().getX() + 0.5D, cz = s.stand().getZ() + 0.5D;
        if (Math.hypot(this.mob.getX() - cx, this.mob.getZ() - cz) < OUT_PUSH_RANGE) {
            // keep it moving outward until it is clear of the rail, so a short hop does not drop onto the hull
            Vec3 v = this.mob.getDeltaMovement();
            this.mob.setDeltaMovement(s.out().getStepX() * OUT_PUSH, v.y, s.out().getStepZ() * OUT_PUSH);
        }
    }

    private void onSuccess(Overboard s) {
        this.done = true;
        // Water cancels fall damage (entering water resets fall distance). The chase request lets BoardBoatGoal /
        // SummonBoatGoal put it in a boat at once.
        this.mob.requestBoatChase(CHASE_REQUEST_TICKS);
        // A homeless deck crewman can then come back aboard by the rope.
        if (this.mob.getShipHomePos() == null) this.mob.setShipHome(s.stand());
    }

    // ---- helpers ----

    private ShipPathNavigation probe() {
        ShipPathNavigation nav = this.probeNav;
        if (nav == null) {
            nav = new ShipPathNavigation(this.mob, this.mob.level());
            this.probeNav = nav;
        }
        return nav;
    }

    /** One path search from the shared per-tick allowance; false = over budget, try again in a few ticks. */
    private boolean takeSearch(long now) {
        if (now != budgetTick) {
            budgetTick = now;
            budgetUsed = 0;
        }
        if (budgetUsed >= MAX_SEARCHES_PER_TICK) {
            this.nextEval = now + 1 + this.mob.getRandom().nextInt(4);   // deferred, not a failure
            return false;
        }
        budgetUsed++;
        return true;
    }

    private void block(BlockPos stand, long until) {
        long key = stand.asLong();
        if (until > this.blocked.getOrDefault(key, Long.MIN_VALUE)) this.blocked.put(key, until);
    }

    private boolean isBlocked(BlockPos stand, long now) {
        long key = stand.asLong();
        long until = this.blocked.getOrDefault(key, Long.MIN_VALUE);
        if (until == Long.MIN_VALUE) return false;
        if (now < until) return true;
        this.blocked.remove(key);
        return false;
    }
}
