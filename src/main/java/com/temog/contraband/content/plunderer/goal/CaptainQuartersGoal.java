// New (plunderer v3, lord lane). The Plunderlord's idle state: he lives in the captain's quarters behind the gold door. Idle he
// stands or paces inside with the door shut; if he finds himself outside with nothing to do he walks home through the door
// and closes it behind him. It holds MOVE the whole time he is home, which also keeps the home-aware stroll from walking him
// into the closed door. Higher-priority goals (bell, hide, lure, fight, water escape) preempt it.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.PlundererVariant;
import com.temog.contraband.content.plunderer.weapon.ShadowStep;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.List;

public class CaptainQuartersGoal extends Goal {
    private static final int EVAL_INTERVAL = 20;
    private static final double MAX_HOME_DIST = 40.0D;       // farther than this is ReturnToShipGoal's job
    private static final double HOME_SPEED = 0.8D;
    private static final double PACE_SPEED = 0.6D;
    private static final int FAIL_BLINK_TICKS = 200;         // a home walk that keeps failing, unseen, ends in a silent blink
    private static final int DOOR_CHECK = 20;

    private final PlundererEntity captain;
    private final CaptainDoorWalk walk;
    private long nextEval;
    @Nullable private CaptainQuarters.Layout layout;
    @Nullable private StructureStart ship;
    private boolean walkBegun;
    private long firstFailAt = -1L;
    private long nextPaceAt;

    public CaptainQuartersGoal(PlundererEntity captain) {
        this.captain = captain;
        this.walk = new CaptainDoorWalk(captain);
        this.setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    private boolean eligible() {
        PlundererEntity c = this.captain;
        if (c.getVariant() != PlundererVariant.CAPTAIN || c.isDecoy() || !c.isAlive()) return false;
        if (c.isPassenger() || c.isInWater() || c.isCaptainEngaged()) return false;
        if (!(c.level() instanceof ServerLevel sl)) return false;
        StructureStart ship = c.getBoardingShip();
        CaptainQuarters.Layout l = CaptainQuarters.of(sl, ship, c);
        if (l == null) return false;
        if (c.distanceToSqr(Vec3.atCenterOf(l.anchor())) > MAX_HOME_DIST * MAX_HOME_DIST) return false;
        this.ship = ship;
        this.layout = l;
        return true;
    }

    @Override
    public boolean canUse() {
        long now = this.captain.level().getGameTime();
        if (now < this.nextEval) return false;
        this.nextEval = now + EVAL_INTERVAL;
        return this.eligible();
    }

    @Override
    public boolean canContinueToUse() {
        // No target check on purpose: higher-priority goals preempt this one, and holding MOVE keeps the stroll goal away.
        return this.eligible();
    }

    @Override
    public void start() {
        this.walkBegun = false;
        this.firstFailAt = -1L;
        this.nextPaceAt = this.captain.level().getGameTime() + 40 + this.captain.getRandom().nextInt(80);
    }

    @Override
    public void tick() {
        PlundererEntity c = this.captain;
        CaptainQuarters.Layout l = this.layout;
        if (l == null || !(c.level() instanceof ServerLevel sl)) return;
        long now = sl.getGameTime();
        if (!l.contains(c)) {
            this.walkOutsideToQuarters(sl, l, now);
            return;
        }
        this.walkBegun = false;
        this.firstFailAt = -1L;
        if (c.tickCount % DOOR_CHECK == 0 && CaptainQuarters.isDoorBlock(sl, l) && !CaptainQuarters.isDoorClosed(sl, l)
                && c.distanceToSqr(Vec3.atCenterOf(l.door())) >= 4.0D
                && CaptainQuarters.doorClear(sl, l) && !CaptainQuarters.intruderInside(sl, c, l)) {
            CaptainQuarters.setDoor(sl, l, c, false);
        }
        if (now >= this.nextPaceAt) {
            this.nextPaceAt = now + 120 + c.getRandom().nextInt(120);
            List<BlockPos> cells = l.cellList();
            BlockPos cell = cells.get(c.getRandom().nextInt(cells.size()));
            c.getNavigation().moveTo(cell.getX() + 0.5D, cell.getY(), cell.getZ() + 0.5D, PACE_SPEED);
        }
    }

    private void walkOutsideToQuarters(ServerLevel sl, CaptainQuarters.Layout l, long now) {
        PlundererEntity c = this.captain;
        if (!this.walkBegun) {
            this.walkBegun = true;
            this.walk.begin(l, l.anchor(), HOME_SPEED, true);
        }
        CaptainDoorWalk.Status st = this.walk.tick();
        if (st == CaptainDoorWalk.Status.WALKING) return;
        this.walkBegun = false;   // ARRIVED re-checks next tick (inside, then); FAILED retries from scratch
        if (st != CaptainDoorWalk.Status.FAILED) {
            this.firstFailAt = -1L;
            return;
        }
        if (this.firstFailAt < 0L) this.firstFailAt = now;
        if (now - this.firstFailAt < FAIL_BLINK_TICKS || CaptainShipLedger.seenByPlayer(sl, c.position())) return;
        // Stuck outside for a long time and nobody is watching: relocate silently, like the Mirage teleport.
        Vec3 stand = CaptainShipBounds.findShipStand(c, l.anchor().getX() + 0.5D, l.anchor().getY(), l.anchor().getZ() + 0.5D, this.ship);
        if (stand != null && !c.isPassenger() && !c.isVehicle()) ShadowStep.blink(sl, c, stand, false, false);
        this.firstFailAt = -1L;
    }

    @Override
    public void stop() {
        this.walk.stop();
        this.captain.getNavigation().stop();
        this.walkBegun = false;
    }
}
