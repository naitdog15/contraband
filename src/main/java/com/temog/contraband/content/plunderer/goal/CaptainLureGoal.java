// New (plunderer v3, lord lane). The walk out to the open deck, then the stand-off. Runs once he has decided to fight (engaged) and
// before the v2 fight may start: he leaves his quarters on foot (opening the door), turns to face the target on an open main-deck
// spot, shouts once, and waits a moment for the target to come to him. He only teleports there when walking fails.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.PlundererRegistry;
import com.temog.contraband.content.plunderer.PlundererVariant;
import com.temog.contraband.content.plunderer.weapon.ShadowStep;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.EnumSet;

public class CaptainLureGoal extends Goal {
    private static final double WALK_SPEED = 1.3D;
    private static final int WALK_LIMIT = 160;
    private static final int STANDOFF_MAX = 40;
    private static final double STANDOFF_NEAR = 6.0D;
    private static final int STUCK_TICKS = 20;
    private static final double STUCK_PROGRESS = 0.3D;

    private enum Phase { WALK, STANDOFF }

    private final PlundererEntity captain;
    private final CaptainDoorWalk walk;
    private Phase phase = Phase.WALK;
    @Nullable private StructureStart ship;
    @Nullable private Vec3 spot;
    private int walkTicks;
    private int standTicks;
    private int lureStart;           // tickCount, to compare with getLastHurtByMobTimestamp
    private int lastProgressTick;
    private double bestDist;
    private boolean done;

    public CaptainLureGoal(PlundererEntity captain) {
        this.captain = captain;
        this.walk = new CaptainDoorWalk(captain);
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public boolean canUse() {
        PlundererEntity c = this.captain;
        if (c.getVariant() != PlundererVariant.CAPTAIN || c.isDecoy() || !ContrabandConfig.Plunderer.CAPTAIN_MINIBOSS.get()) return false;
        if (!c.isAlive() || c.isPassenger() || c.isInWaterOrBubble()) return false;
        return c.isCaptainEngaged() && !c.isStandOffDone() && CaptainMind.isThreat(c, c.getTarget());
    }

    @Override
    public boolean canContinueToUse() {
        PlundererEntity c = this.captain;
        return !this.done && c.isCaptainEngaged() && c.isAlive() && !c.isPassenger() && !c.isInWaterOrBubble();
    }

    @Override
    public void start() {
        PlundererEntity c = this.captain;
        this.done = false;
        this.spot = null;
        this.walkTicks = 0;
        this.standTicks = 0;
        this.lureStart = c.tickCount;
        this.lastProgressTick = 0;
        this.bestDist = Double.MAX_VALUE;
        this.ship = c.getBoardingShip();
        if (this.ship == null || !(c.level() instanceof ServerLevel sl)) {
            this.finish();
            return;
        }
        CaptainQuarters.Layout l = CaptainQuarters.of(sl, this.ship, c);
        if ((l == null || !l.contains(c)) && CaptainQuarters.isOpenStand(sl, c, c.position())) {
            this.beginStandOff();
            return;
        }
        this.spot = CaptainQuarters.standOffSpot(c, l, this.ship);
        if (this.spot == null) {
            this.finish();
            return;
        }
        // Never close the door while luring: the target may follow him out.
        this.walk.begin(l, BlockPos.containing(this.spot), WALK_SPEED, false);
        this.phase = Phase.WALK;
    }

    /** No open spot to stand on, or the stand-off is over: the fight may start. */
    private void finish() {
        this.captain.markStandOffDone();
        this.done = true;
    }

    private void beginStandOff() {
        this.phase = Phase.STANDOFF;
        this.standTicks = 0;
        this.captain.getNavigation().stop();
        this.captain.setAggressive(true);
        this.captain.playSound(PlundererRegistry.PLUNDERER_CELEBRATE.get(), 1.2F, 0.8F);
    }

    @Override
    public void tick() {
        if (this.done || !(this.captain.level() instanceof ServerLevel sl)) return;
        if (this.phase == Phase.WALK) this.tickWalk(sl);
        else this.tickStandOff();
    }

    private void tickWalk(ServerLevel sl) {
        PlundererEntity c = this.captain;
        Vec3 spot = this.spot;
        if (spot == null) {
            this.finish();
            return;
        }
        this.walkTicks++;
        CaptainDoorWalk.Status st = this.walk.tick();
        if (st == CaptainDoorWalk.Status.ARRIVED) {
            this.beginStandOff();
            return;
        }
        LivingEntity target = c.getTarget();
        double dx = c.getX() - spot.x, dz = c.getZ() - spot.z;
        double dist = Math.sqrt(dx * dx + dz * dz);
        if (dist < this.bestDist - STUCK_PROGRESS) {
            this.bestDist = dist;
            this.lastProgressTick = this.walkTicks;
        }
        // He is never a passive punching bag: the usual trespass case has the target standing between him and the door.
        boolean stuck = this.walkTicks - this.lastProgressTick >= STUCK_TICKS;
        boolean hitByTarget = target != null && c.getLastHurtByMob() == target && c.getLastHurtByMobTimestamp() > this.lureStart;
        boolean crowded = target != null && c.distanceToSqr(target) <= 4.0D;
        if (st == CaptainDoorWalk.Status.FAILED || this.walkTicks >= WALK_LIMIT || stuck || hitByTarget || crowded) this.teleportFallback(sl, spot);
    }

    /** Visible blink with the existing fx, only when walking failed; otherwise he gives up the lure and just fights where he stands. */
    private void teleportFallback(ServerLevel sl, Vec3 spot) {
        PlundererEntity c = this.captain;
        if (!c.isPassenger() && !c.isVehicle() && CaptainShipBounds.isValidStand(c, spot, this.ship)) {
            this.walk.stop();
            ShadowStep.blink(sl, c, spot, false, true);
            this.beginStandOff();
        } else {
            this.finish();
        }
    }

    private void tickStandOff() {
        PlundererEntity c = this.captain;
        LivingEntity target = c.getTarget();
        if (target == null) {
            this.finish();
            return;
        }
        c.getLookControl().setLookAt(target, 30.0F, 30.0F);
        this.standTicks++;
        if (c.distanceToSqr(target) <= STANDOFF_NEAR * STANDOFF_NEAR || this.standTicks >= STANDOFF_MAX || c.hurtTime > 0) this.finish();
    }

    @Override
    public void stop() {
        // Interrupted (water, a boat): standOffDone stays false, so the lure restarts afterwards.
        this.walk.stop();
        this.captain.getNavigation().stop();
        this.spot = null;
    }
}
