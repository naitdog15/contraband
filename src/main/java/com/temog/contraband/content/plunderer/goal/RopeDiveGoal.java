package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.PlundererVariant;
import com.temog.contraband.content.plunderer.nav.HullAccess;
import com.temog.contraband.content.plunderer.nav.HullAccess.Rope;
import com.temog.contraband.content.plunderer.nav.ShipPathNavigation;
import com.temog.contraband.core.cannon.CannonClaimManager;
import com.temog.contraband.core.cannon.CannonMount;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

/** Priority 3: walk to a boarding rope's deck exit, lower into the sea, then take a boat to chase. */
public class RopeDiveGoal extends Goal {
    private enum Phase { WALK, ENTER, LOWER, WATER }

    private final PlundererEntity mob;
    @Nullable private Rope rope;
    @Nullable private Rope candidate;
    @Nullable private CannonMount.Id ropeId;
    @Nullable private ShipPathNavigation probeNav;
    private Phase phase = Phase.WALK;
    private int phaseTicks;
    private long nextEval;
    private long nextProbe;
    private long retryAfter;
    private boolean done;
    private boolean failed;

    public RopeDiveGoal(PlundererEntity mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private boolean eligible() {
        LivingEntity target = this.mob.getTarget();
        return ContrabandConfig.Plunderer.ROPE_DIVE_ENABLED.get()
                && ContrabandConfig.Plunderer.USE_BOATS.get() && ContrabandConfig.Plunderer.HUNT_AT_SEA.get()
                && this.mob.isAlive() && this.mob.usesCrewBoatAi() && this.mob.getVariant() != PlundererVariant.GUNNER
                && !this.mob.isManningCannon() && !this.mob.isBoatLockedOut() && !this.mob.isPassenger()
                && !this.mob.isBoardingRope() && this.mob.getZone() == PlundererZones.PlundererZone.ABOARD
                && target != null && target.isAlive() && !CombatRangePolicy.isAllied(this.mob, target)
                && this.targetAtSea(target) && this.mob.mayLeaveShipFor(target);   // owner 2026-10-18: cannon first, fewer leave for a boat target
    }

    // Perf: eligible() runs every tick (canUse, prefersRope, canContinueToUse); the target's zone is re-classified at most every 10 ticks.
    private boolean cachedTargetSeas;
    private long cachedTargetSeasAt = Long.MIN_VALUE;
    private int cachedTargetId = -1;

    private boolean targetAtSea(LivingEntity target) {
        long now = this.mob.level().getGameTime();
        if (target.getId() != this.cachedTargetId || now - this.cachedTargetSeasAt >= 10L) {
            this.cachedTargetId = target.getId();
            this.cachedTargetSeasAt = now;
            this.cachedTargetSeas = this.mob.getTargetZone(target) == PlundererZones.PlundererZone.SEAS;
        }
        return this.cachedTargetSeas;
    }

    /** Keep the rail-hop fallback for ships without a reachable usable rope. Probes use private navigation. */
    public boolean prefersRope() {
        if (!this.eligible() || !(this.mob.level() instanceof ServerLevel sl)) return false;
        long now = sl.getGameTime();
        if (now < this.retryAfter) return false;
        if (now < this.nextProbe) return this.candidate != null && HullAccess.isRopeStillUsable(sl, this.candidate);
        this.nextProbe = now + 20;
        this.candidate = null;
        StructureStart ship = this.mob.getCurrentShip();
        if (ship == null) return false;
        List<Rope> ropes = new ArrayList<>(HullAccess.ropes(sl, ship));
        ropes.sort(Comparator.comparingDouble(r -> this.mob.distanceToSqr(r.exit().getX() + 0.5D,
                r.exit().getY(), r.exit().getZ() + 0.5D)));
        if (this.probeNav == null) this.probeNav = new ShipPathNavigation(this.mob, sl);
        int probes = 0;
        for (Rope r : ropes) {
            if (!HullAccess.isRopeStillUsable(sl, r)) continue;
            if (!PlundererAICommon.canUseReserveBoat(this.mob, r.berth()) && sl.getEntitiesOfClass(Boat.class, new AABB(r.berth()).inflate(10.0D),
                    b -> BoardBoatGoal.isBoardable(this.mob, b, false)).isEmpty()) continue;
            if (++probes > 2) break;
            Path path = this.probeNav.createPath(r.exit(), 0);
            if (path != null && path.canReach()) { this.candidate = r; return true; }
        }
        return false;
    }

    @Override
    public boolean canUse() {
        if (this.mob.isRifleTaskActive()) return false;   // exclusive gunner rifle task
        if (!this.eligible() || !(this.mob.level() instanceof ServerLevel sl)) return false;
        long now = sl.getGameTime();
        if (now < this.nextEval) return false;
        this.nextEval = now + 20 + this.mob.getRandom().nextInt(5);
        int grace = ContrabandConfig.Plunderer.ROPE_DIVE_GRACE_TICKS.get();
        int atSea = this.mob.getSeaChaseTicks();
        if (atSea < grace) return false;
        StructureStart ship = this.mob.getCurrentShip();
        if (ship == null) return false;
        AABB zone = AABB.of(ship.getBoundingBox()).inflate(PlundererAICommon.SEA_HUNT_LEASH, 8, PlundererAICommon.SEA_HUNT_LEASH);
        int chasers = sl.getEntitiesOfClass(PlundererEntity.class, zone, e -> e != this.mob && e.isAlive() && e.usesCrewBoatAi()
                && (e.isLaunchingBoat() || e.hasBoatChaseRequest() || (e.getVehicle() instanceof Boat && !e.isHomeAtSea()))).size();
        if (chasers >= ContrabandConfig.Plunderer.MAX_BOAT_CHASERS.get()) return false;
        float ramp = Mth.clamp((atSea - grace) / (float) ContrabandConfig.Plunderer.ROPE_DIVE_RAMP_TICKS.get(), 0.0F, 1.0F);
        if (this.mob.getRandom().nextFloat() >= ContrabandConfig.Plunderer.ROPE_DIVE_MAX_CHANCE.get() * ramp) return false;
        if (!this.prefersRope()) return false;
        this.rope = this.candidate;
        return true;
    }

    @Override
    public boolean requiresUpdateEveryTick() { return true; }

    @Override
    public void start() {
        this.done = false;
        this.failed = false;
        this.enter(Phase.WALK);
        this.mob.setLaunchingBoat(true);   // shared with LaunchBoatGoal's per-ship cap
        if (this.rope == null || !(this.mob.level() instanceof ServerLevel sl)) { this.failed = true; return; }
        this.ropeId = CannonMount.Id.ofBlock(sl, this.rope.column());
        Path path = this.mob.getNavigation().createPath(this.rope.exit(), 0);
        if (path == null || !path.canReach()) { this.failed = true; return; }
        this.mob.getNavigation().moveTo(path, 1.2D);
    }

    @Override
    public boolean canContinueToUse() {
        if (this.mob.isRifleTaskActive()) return false;   // exclusive gunner rifle task
        if (this.done || this.failed || this.rope == null || !this.mob.isAlive() || this.mob.isPassenger()) return false;
        return this.phase != Phase.WALK || this.eligible();   // a descent in progress finishes
    }

    @Override
    public boolean isInterruptable() { return this.phase == Phase.WALK; }

    @Override
    public void stop() {
        this.mob.getNavigation().stop();
        this.mob.setLaunchingBoat(false);
        if (this.ropeId != null) CannonClaimManager.release(this.ropeId, this.mob);
        if (this.failed) this.retryAfter = this.mob.level().getGameTime() + 400;
        this.ropeId = null;
        this.rope = null;
        this.candidate = null;
        this.nextProbe = 0;
    }

    @Override
    public void tick() {
        Rope r = this.rope;
        if (r == null || this.done || this.failed) return;
        this.phaseTicks++;
        this.mob.getLookControl().setLookAt(r.centreX(), this.mob.getEyeY() - 1.0D, r.centreZ());
        if (this.phase == Phase.WALK) {
            double ex = r.exit().getX() + 0.5D, ez = r.exit().getZ() + 0.5D;
            double h = Math.hypot(ex - this.mob.getX(), ez - this.mob.getZ());
            if (this.phaseTicks > 200) { this.failed = true; return; }
            if (h <= 0.5D && Math.abs(this.mob.getY() - r.exit().getY()) <= 0.5D && this.mob.onGround()) {
                if (!(this.mob.level() instanceof ServerLevel sl) || !HullAccess.isRopeStillUsable(sl, r)) { this.failed = true; return; }
                if (this.ropeId != null && CannonClaimManager.tryClaim(this.ropeId, this.mob)) {
                    this.mob.getNavigation().stop();
                    this.enter(Phase.ENTER);
                }
            } else if (this.mob.getNavigation().isDone()) {
                if (h <= 1.2D) this.mob.getMoveControl().setWantedPosition(ex, r.exit().getY(), ez, 1.0D);
                else if (this.phaseTicks % 20 == 0) this.mob.getNavigation().moveTo(ex, r.exit().getY(), ez, 1.2D);
            }
            return;
        }
        if (this.ropeId == null || !CannonClaimManager.tryClaim(this.ropeId, this.mob)) { this.failed = true; return; }
        this.mob.getNavigation().stop();
        this.mob.resetFallDistance();
        double ox = r.centreX() - this.mob.getX(), oz = r.centreZ() - this.mob.getZ();
        double h = Math.hypot(ox, oz);
        if (this.phase == Phase.ENTER) {
            if (this.phaseTicks > 40) { this.failed = true; return; }
            double scale = h > 1.0E-4D ? Math.min(0.15D, h) / h : 0.0D;
            // Reverse the boarding EXIT: hold deck height until centred over the shaft.
            this.mob.setDeltaMovement(ox * scale, 0.0D, oz * scale);
            if (h <= 0.25D) this.enter(Phase.LOWER);
        } else if (this.phase == Phase.LOWER) {
            if (this.phaseTicks > 40 + 8 * (r.exit().getY() - r.bottomY())) { this.failed = true; return; }
            double dx = Mth.clamp(ox * 0.5D, -0.1D, 0.1D), dz = Mth.clamp(oz * 0.5D, -0.1D, 0.1D);
            this.mob.setDeltaMovement(dx, h > 0.25D ? 0.0D : -0.2D, dz);
            if (this.mob.getY() <= Math.max(r.bottomY(), r.waterY() + 0.5D)) this.enter(Phase.WATER);
        } else {
            if (this.mob.isInWater()) {
                this.done = true;
                this.mob.requestBoatChase(200);
                if (this.mob.getShipHomePos() == null) this.mob.setShipHome(r.exit());
                return;
            }
            if (this.phaseTicks > 60) { this.failed = true; return; }
            // The rope foot can be dry: step out to its open-water berth before handing off to the boat goals.
            double bx = r.berth().getX() + 0.5D - this.mob.getX(), bz = r.berth().getZ() + 0.5D - this.mob.getZ();
            double d = Math.hypot(bx, bz);
            double scale = d > 1.0E-4D ? Math.min(0.15D, d) / d : 0.0D;
            this.mob.setDeltaMovement(bx * scale, -0.2D, bz * scale);
        }
    }

    private void enter(Phase next) {
        this.phase = next;
        this.phaseTicks = 0;
    }
}
