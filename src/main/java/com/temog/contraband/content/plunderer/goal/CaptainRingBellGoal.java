// New (DESIGN2 s6.6). The Captain's ship alarm: bosun call, walk to the galleon's bell and ring it three times; with no
// reachable bell he only pipes (same alarm, no bell). Captain only (user ruling). Timing facts as in CaptainAbilityGoal:
// canUse is throttled by game time, the goal ticks itself every tick, flags are fixed in the constructor.
// After the alarm, CaptainHideGoal takes over (plunderer v2 coward phase). v3: he answers a crew report from inside his quarters,
// opens the door to reach the bell, and stops ringing once he is provoked (engaged).
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.galleon.GalleonShips;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.PlundererVariant;
import com.temog.contraband.content.plunderer.alarm.ShipAlarm;
import com.temog.contraband.content.plunderer.weapon.ShadowStep;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

public class CaptainRingBellGoal extends Goal {
    private static final int EVAL_INTERVAL = 20;
    private static final double THREAT_RANGE = 24.0D;
    private static final int CALL_TICKS = 15;            // bosun call before he walks (notes at 0, 4, 8, 14)
    private static final int PIPE_TICKS = 20;
    private static final int WALK_TIMEOUT = 120;
    private static final int WALK_TIMEOUT_DOOR = 200;    // v3: includes opening the quarters door
    private static final int MAX_GOAL_TICKS = 200;
    private static final int MAX_GOAL_TICKS_DOOR = 320;
    private static final int RINGS = 3;
    private static final int RING_GAP = 10;
    private static final int COOLDOWN_DONE = 600;
    private static final int COOLDOWN_INTERRUPTED = 100;
    private static final double RING_DIST_SQR = 9.0D;
    private static final double SPOT_DIST_SQR = 1.5D * 1.5D;   // horizontal, to the centre of the ring spot
    private static final int[] CALL_TICKS_AT = {0, 4, 8, 14};

    private enum Mode { BELL, PIPE }

    private final PlundererEntity captain;
    private final CaptainDoorWalk walk;
    private long nextEval;
    private long cooldownUntil;

    private Mode mode = Mode.PIPE;
    @Nullable private BlockPos bell;
    @Nullable private BlockPos ringSpot;
    @Nullable private Path ringPath;
    @Nullable private CaptainQuarters.Layout layout;
    private boolean viaDoor;           // v3: he starts in the quarters, so the walk goes through the (gold) door
    private boolean doorWalkBegun;
    private int tickInGoal;
    private int phaseTick;       // ticks in the current stage (call, then walk, then ring)
    private boolean calling;
    private int rings;
    private boolean raised;
    private boolean done;

    public CaptainRingBellGoal(PlundererEntity captain) {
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
        if (c.getVariant() != PlundererVariant.CAPTAIN || c.isDecoy()) return false;
        long now = c.level().getGameTime();
        if (now < this.nextEval) return false;
        this.nextEval = now + EVAL_INTERVAL;
        if (!ContrabandConfig.Plunderer.SHIP_ALARM.get() || !ContrabandConfig.Plunderer.CAPTAIN_MINIBOSS.get()) return false;
        if (!c.isAlive() || c.isPassenger() || c.isInWaterOrBubble() || !c.onGround() || c.isCaptainEngaged()) return false;
        LivingEntity target = c.getTarget();
        if (!CaptainMind.isThreat(c, target) || !AlarmIntruderTargetGoal.isIntruderType(target)) return false;
        StructureStart ship = c.getBoardingShip();
        // Sees the threat himself, or the crew reported it aboard his ship (he may be shut in his quarters).
        boolean seen = c.distanceToSqr(target) <= THREAT_RANGE * THREAT_RANGE && c.hasLineOfSight(target);
        if (!seen && !(ship != null && CaptainMind.nearShip(ship, target))) return false;
        if (c.isAlarmed() || now < this.cooldownUntil) return false;
        if (!(c.level() instanceof ServerLevel level)) return false;
        if (ship == null) return false;
        // Reach is the ship's footprint diagonal, not just THREAT_RANGE: on a 47+ long galleon a stern Plunderlord used to miss
        // the mast bell and silently pipe instead (bell-lane finding).
        BoundingBox box = ship.getBoundingBox();
        double reach = Math.max(THREAT_RANGE, Math.sqrt((double) box.getXSpan() * box.getXSpan() + (double) box.getZSpan() * box.getZSpan()));
        this.bell = GalleonShips.nearestBell(level, ship, c.position(), reach);
        this.ringSpot = null;
        this.ringPath = null;
        this.layout = CaptainQuarters.of(level, ship, c);
        this.viaDoor = false;
        if (this.bell != null) this.planRingSpot(level, this.bell);
        this.mode = this.ringSpot != null ? Mode.BELL : Mode.PIPE;
        return true;
    }

    /** First reachable stand cell next to the bell; keeps its Path for the walk (probes need onGround, see canUse). */
    private void planRingSpot(ServerLevel level, BlockPos bell) {
        BlockState state = level.getBlockState(bell);
        if (!(state.getBlock() instanceof BellBlock)) return;
        List<BlockPos> candidates = new ArrayList<>(4);
        BellAttachType attach = state.getValue(BellBlock.ATTACHMENT);
        if (attach == BellAttachType.FLOOR || attach == BellAttachType.CEILING) {
            for (Direction d : Direction.Plane.HORIZONTAL) candidates.add(bell.relative(d));
        } else {
            // The clockwise / counter-clockwise neighbours are the ringable faces; behind is a fallback within 3 blocks.
            Direction f = state.getValue(BellBlock.FACING);
            candidates.add(bell.relative(f.getClockWise()));
            candidates.add(bell.relative(f.getCounterClockWise()));
            candidates.add(bell.relative(f.getOpposite()));
        }
        int yHint = ShipAlarm.bellDeckY(level, state, bell);
        PathNavigation nav = this.captain.getNavigation();
        // From inside the quarters a closed gold door makes createPath fail, so take the first stand and walk through the door.
        boolean fromInside = this.layout != null && this.layout.contains(this.captain);
        for (BlockPos c : candidates) {
            Vec3 feet = ShadowStep.findStand(level, this.captain, c.getX() + 0.5D, yHint, c.getZ() + 0.5D);
            if (feet == null) continue;
            BlockPos spot = BlockPos.containing(feet);
            if (fromInside) {
                this.ringSpot = spot;
                this.viaDoor = true;
                return;
            }
            Path path = nav.createPath(spot, 0);
            if (path != null && path.canReach()) {
                this.ringSpot = spot;
                this.ringPath = path;
                return;
            }
        }
    }

    @Override
    public void start() {
        this.captain.setAction(PlundererEntity.ACTION_CAST_CREW);   // the gold casting pose doubles as the pipe pose
        this.captain.setCastTicksLeft(30);
        this.captain.getNavigation().stop();
        this.tickInGoal = 0;
        this.phaseTick = 0;
        this.calling = true;
        this.rings = 0;
        this.raised = false;
        this.done = false;
        this.doorWalkBegun = false;
    }

    @Override
    public boolean canContinueToUse() {
        // Losing the target does not cancel it: once started he finishes the alarm.
        return !this.done && this.captain.isAlive() && !this.captain.isPassenger() && !this.captain.isCaptainEngaged()
                && this.tickInGoal < (this.viaDoor ? MAX_GOAL_TICKS_DOOR : MAX_GOAL_TICKS);
    }

    @Override
    public void tick() {
        if (!(this.captain.level() instanceof ServerLevel level)) return;
        this.tickInGoal++;
        LivingEntity target = this.captain.getTarget();
        if (this.mode == Mode.BELL && !this.raised && !this.bellStillThere(level)) this.switchToPipe();
        if (this.mode == Mode.PIPE) this.tickPipe(level, target);
        else this.tickBell(level, target);
    }

    private boolean bellStillThere(ServerLevel level) {
        return this.bell != null && level.getBlockState(this.bell).getBlock() instanceof BellBlock;
    }

    private void switchToPipe() {
        this.mode = Mode.PIPE;
        this.phaseTick = 0;
        this.calling = true;
        this.captain.getNavigation().stop();
        this.captain.setAction(PlundererEntity.ACTION_CAST_CREW);
        this.captain.setCastTicksLeft(30);
    }

    /** Plays the bosun call notes on their ticks (0, 4, 8, 14) of the current stage. */
    private void playCall(ServerLevel level) {
        for (int step = 0; step < CALL_TICKS_AT.length; step++) {
            if (this.phaseTick == CALL_TICKS_AT[step]) ShipAlarm.playBosunCall(level, this.captain.position(), step);
        }
    }

    private void tickPipe(ServerLevel level, @Nullable LivingEntity target) {
        if (target != null) this.captain.getLookControl().setLookAt(target, 30.0F, 30.0F);
        this.captain.getNavigation().stop();
        this.playCall(level);
        if (++this.phaseTick >= PIPE_TICKS) {
            // The rally point becomes the Captain's own position; raise() finds the ship through shipAt.
            this.raised = ShipAlarm.raise(level, this.captain.blockPosition(), this.captain.getBlockY(), this.captain, false, false);
            this.done = true;
        }
    }

    private void tickBell(ServerLevel level, @Nullable LivingEntity target) {
        BlockPos bell = this.bell;
        if (bell == null) {
            this.switchToPipe();
            return;
        }
        if (this.calling) {
            if (target != null) this.captain.getLookControl().setLookAt(target, 30.0F, 30.0F);
            this.playCall(level);
            if (++this.phaseTick >= CALL_TICKS) {
                this.calling = false;
                this.phaseTick = 0;
                this.captain.setAction(PlundererEntity.ACTION_NONE);
            }
            return;
        }
        Vec3 bellCentre = Vec3.atCenterOf(bell);
        BlockPos spot = this.ringSpot;
        if (spot == null) {
            this.switchToPipe();
            return;
        }
        // Arrival is "at the planned stand cell", not just "within 3 blocks of the bell": a captain on the wrong deck or behind
        // the mast would otherwise ring remotely and record the wrong deck (Sol review).
        boolean atSpot = Math.abs(this.captain.getY() - spot.getY()) <= 1.0D
                && this.captain.distanceToSqr(spot.getX() + 0.5D, this.captain.getY(), spot.getZ() + 0.5D) <= SPOT_DIST_SQR
                && this.captain.distanceToSqr(bellCentre) <= RING_DIST_SQR;
        if (!this.raised && !atSpot) {
            if (this.viaDoor) {
                // Through the quarters door (opened by hand), leaving it open behind him: the hide goal shuts it on the way back.
                if (++this.phaseTick > WALK_TIMEOUT_DOOR) {
                    this.switchToPipe();
                    return;
                }
                if (!this.doorWalkBegun) {
                    this.doorWalkBegun = true;
                    this.walk.begin(this.layout, spot, 1.2D, false);
                }
                if (this.walk.tick() == CaptainDoorWalk.Status.FAILED) this.switchToPipe();
                return;
            }
            // Walk to the ring spot; a stale or finished path is re-planned from the same spot.
            if (++this.phaseTick > WALK_TIMEOUT) {
                this.switchToPipe();
                return;
            }
            PathNavigation nav = this.captain.getNavigation();
            if (this.phaseTick == 1 && this.ringPath != null) nav.moveTo(this.ringPath, 1.2D);
            else if (nav.isDone()) nav.moveTo(nav.createPath(spot, 0), 1.2D);
            return;
        }
        // In range: stop, face the bell, sound the alarm first (sets glow immunity before any ring), then ring 3 times.
        this.captain.getNavigation().stop();
        this.captain.getLookControl().setLookAt(bellCentre.x, bellCentre.y, bellCentre.z);
        if (!this.raised) {
            this.raised = ShipAlarm.raise(level, bell, spot.getY(), this.captain, false, true);
            this.phaseTick = 0;
            if (!this.raised) {
                this.done = true;
                return;
            }
        }
        if (this.phaseTick % RING_GAP == 0 && this.rings < RINGS) {
            if (level.getBlockState(bell).getBlock() instanceof BellBlock bellBlock) {
                this.captain.swing(InteractionHand.MAIN_HAND);
                // The public 4-arg attemptToRing skips isProperHit, so he rings from any side; the event cause is him.
                bellBlock.attemptToRing(this.captain, level, bell, Direction.getNearest(
                        this.captain.getX() - (bell.getX() + 0.5D), 0.0D, this.captain.getZ() - (bell.getZ() + 0.5D)));
            }
            this.rings++;
        }
        this.phaseTick++;
        if (this.rings >= RINGS) this.done = true;
    }

    @Override
    public void stop() {
        if (this.captain.getAction() == PlundererEntity.ACTION_CAST_CREW) this.captain.setAction(PlundererEntity.ACTION_NONE);
        this.captain.getNavigation().stop();
        long now = this.captain.level().getGameTime();
        this.cooldownUntil = now + (this.raised ? COOLDOWN_DONE : COOLDOWN_INTERRUPTED);
        this.bell = null;
        this.ringSpot = null;
        this.ringPath = null;
        this.walk.stop();
        this.layout = null;
        this.viaDoor = false;
    }
}
