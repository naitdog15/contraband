// New (plunderer v2, lord lane; reworked in v3). The Plunderlord's coward phase: with a threat known and no provocation, he goes
// back into his quarters, closes the door and waits while the crew fights. Walks only (no teleport while hiding). It ends when
// he is provoked or the last stand starts (CaptainMind engages him), the threat is gone, or the alarm is over.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.PlundererVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

public class CaptainHideGoal extends Goal {
    private static final int EVAL_INTERVAL = 10;
    private static final double MIN_SPOT_DIST = 10.0D;
    private static final int SAMPLES = 24;
    private static final int REPLAN_MAX = 2;
    private static final int LOST_TICKS = 40;
    private static final int FALLBACK_INVIS = 100;
    private static final int FALLBACK_REFRESH = 80;
    private static final double HIDE_SPEED = 1.25D;

    private final PlundererEntity captain;
    private final CaptainDoorWalk walk;
    private long nextEval;
    @Nullable private LivingEntity threat;
    @Nullable private BlockPos spot;
    @Nullable private CaptainQuarters.Layout layout;
    private boolean walking;
    private boolean triedPlan;
    private int replans;
    private int noTargetTicks;
    private int tickInGoal;
    private boolean fallbackInvisible;
    private boolean done;

    public CaptainHideGoal(PlundererEntity captain) {
        this.captain = captain;
        this.walk = new CaptainDoorWalk(captain);
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    /**
     * The alarm gate: CaptainRingBellGoal and this goal are both priority 1 with MOVE+LOOK, and equal priorities never interrupt
     * each other. Without it this goal (polled every 10 ticks) would usually start before the bell goal (every 20) once a crew
     * report sets his target, and the bell would never ring. So: threat known, the bell raises the alarm, then he hides.
     */
    private boolean alarmGate() {
        return this.captain.isAlarmed() || !ContrabandConfig.Plunderer.SHIP_ALARM.get();
    }

    @Override
    public boolean canUse() {
        PlundererEntity c = this.captain;
        long now = c.level().getGameTime();
        if (now < this.nextEval) return false;
        this.nextEval = now + EVAL_INTERVAL;
        if (c.getVariant() != PlundererVariant.CAPTAIN || c.isDecoy()) return false;
        if (!ContrabandConfig.Plunderer.CAPTAIN_MINIBOSS.get() || !this.alarmGate()) return false;
        if (!c.isAlive() || c.isPassenger() || c.isInWaterOrBubble() || c.isCaptainEngaged()) return false;
        LivingEntity t = c.getTarget();
        if (!CaptainMind.isThreat(c, t)) return false;
        // A villager far out at sea, targeted through SeaTargetGoal, must not keep him hiding forever.
        StructureStart ship = c.getBoardingShip();
        if (ship == null || !CaptainMind.nearShip(ship, c) || !CaptainMind.nearShip(ship, t)) return false;
        this.threat = t;
        return true;
    }

    @Override
    public void start() {
        PlundererEntity c = this.captain;
        this.done = false;
        this.replans = 0;
        this.noTargetTicks = 0;
        this.tickInGoal = 0;
        this.fallbackInvisible = false;
        this.triedPlan = false;
        this.spot = null;
        this.walking = false;
        c.startHiding();
        c.setAggressive(false);
        this.layout = c.level() instanceof ServerLevel sl ? CaptainQuarters.of(sl, c.getBoardingShip(), c) : null;
        if (this.layout != null) {
            this.walk.begin(this.layout, this.layout.anchor(), HIDE_SPEED, true);
            this.walking = true;
            return;
        }
        this.planSpot();
        if (this.spot == null) {
            // No reachable hiding spot: vanish where he stands instead (same signature as the Shadow Step cloak).
            c.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, FALLBACK_INVIS, 0, false, false, false));
            this.fallbackInvisible = true;
        }
    }

    @Override
    public boolean canContinueToUse() {
        PlundererEntity c = this.captain;
        return !this.done && c.isHiding() && !c.isCaptainEngaged() && c.isAlive() && !c.isPassenger() && !c.isInWaterOrBubble()
                && this.alarmGate();
    }

    @Override
    public void tick() {
        PlundererEntity c = this.captain;
        this.tickInGoal++;
        if (this.shouldBreak()) {
            c.endHiding();
            this.done = true;
            return;
        }
        LivingEntity threat = this.threat;
        if (threat == null) return;   // shouldBreak already ended the goal in that case
        if (this.layout != null) {
            this.tickInQuarters(threat);
        } else {
            this.tickOnDeck(threat);
        }
        if (this.fallbackInvisible && this.tickInGoal % FALLBACK_REFRESH == 0) {
            c.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, FALLBACK_INVIS, 0, false, false, false));
        }
    }

    private void tickInQuarters(LivingEntity threat) {
        PlundererEntity c = this.captain;
        CaptainQuarters.Layout l = this.layout;
        if (l == null || !(c.level() instanceof ServerLevel sl)) return;
        if (this.walking) {
            CaptainDoorWalk.Status st = this.walk.tick();
            if (st == CaptainDoorWalk.Status.WALKING) return;
            this.walking = false;
            c.getNavigation().stop();
            if (st == CaptainDoorWalk.Status.FAILED && !this.triedPlan) {
                // The door walk could not get through: fall back to one ordinary hiding spot on the ship.
                this.triedPlan = true;
                this.layout = null;
                this.planSpot();
                return;
            }
        }
        // Arrived (or holding): shut the door if it was left open, then watch the door, or the threat if it can see him.
        if (CaptainQuarters.isDoorBlock(sl, l) && !CaptainQuarters.isDoorClosed(sl, l) && l.contains(c)
                && c.distanceToSqr(Vec3.atCenterOf(l.door())) >= 4.0D
                && CaptainQuarters.doorClear(sl, l) && !CaptainQuarters.intruderInside(sl, c, l)) {
            CaptainQuarters.setDoor(sl, l, c, false);
        }
        if (c.hasLineOfSight(threat)) c.getLookControl().setLookAt(threat.getX(), threat.getEyeY(), threat.getZ());
        else c.getLookControl().setLookAt(Vec3.atCenterOf(l.door()));
    }

    private void tickOnDeck(LivingEntity threat) {
        PlundererEntity c = this.captain;
        BlockPos spot = this.spot;
        if (spot != null) {
            PathNavigation nav = c.getNavigation();
            double dx = c.getX() - (spot.getX() + 0.5D);
            double dz = c.getZ() - (spot.getZ() + 0.5D);
            boolean there = dx * dx + dz * dz <= 1.5D * 1.5D && Math.abs(c.getY() - spot.getY()) <= 1.0D;
            if (!there) {
                // Throttled: an unreachable spot must not path every tick.
                if (nav.isDone() && this.tickInGoal % 10 == 0) nav.moveTo(spot.getX() + 0.5D, spot.getY(), spot.getZ() + 0.5D, HIDE_SPEED);
            } else {
                nav.stop();
                c.getLookControl().setLookAt(threat.getX(), threat.getEyeY(), threat.getZ());
            }
        }
        if (this.tickInGoal % 40 == 0 && threat.hasLineOfSight(c) && this.replans < REPLAN_MAX) {
            this.replans++;
            this.planSpot();
        }
    }

    /** Target flicker: a single null getTarget() never counts as lost; only LOST_TICKS in a row, and only once the alarm is over. */
    private boolean shouldBreak() {
        PlundererEntity c = this.captain;
        if (!c.isHiding()) return true;
        LivingEntity threat = this.threat;
        if (threat == null || !threat.isAlive() || threat.isRemoved() || threat.level() != c.level()) return true;
        this.noTargetTicks = c.getTarget() == null ? this.noTargetTicks + 1 : 0;
        return !c.isAlarmed() && this.noTargetTicks >= LOST_TICKS;
    }

    /** No-quarters fallback: samples hull cells, scores them (far from the target, below it, out of its sight) and walks to the best reachable one. */
    private void planSpot() {
        this.spot = null;
        PlundererEntity c = this.captain;
        StructureStart ship = c.getBoardingShip();
        LivingEntity threat = this.threat;
        if (ship == null || threat == null) return;
        List<BoundingBox> hull = CaptainShipBounds.hullBoxes(ship);
        if (hull.isEmpty()) return;
        int top = CaptainShipBounds.hullTopY(ship);
        RandomSource rnd = c.getRandom();
        Vec3 eye = threat.getEyePosition();
        List<Vec3> stands = new ArrayList<>();
        List<Double> scores = new ArrayList<>();
        for (int i = 0; i < SAMPLES; i++) {
            BoundingBox b = hull.get(rnd.nextInt(hull.size()));
            double x = b.minX() + rnd.nextInt(b.getXSpan()) + 0.5D;
            double z = b.minZ() + rnd.nextInt(b.getZSpan()) + 0.5D;
            int yHint = b.minY() + 1 + rnd.nextInt(Math.max(1, Math.min(b.maxY(), top) - b.minY()));
            Vec3 s = CaptainShipBounds.findShipStand(c, x, yHint, z, ship);
            if (s == null) continue;
            double dist = s.distanceTo(threat.position());
            if (dist < MIN_SPOT_DIST) continue;
            boolean below = s.y <= threat.getY() - 2.0D;
            boolean hidden = c.level().clip(new ClipContext(eye, s.add(0.0D, 1.6D, 0.0D), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, c)).getType() != HitResult.Type.MISS;
            stands.add(s);
            scores.add(dist + (below ? 8.0D : 0.0D) + (hidden ? 10.0D : 0.0D));
        }
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < stands.size(); i++) order.add(i);
        order.sort(Comparator.comparingDouble((Integer i) -> scores.get(i)).reversed());
        int tries = Math.min(6, order.size());
        for (int k = 0; k < tries; k++) {
            Vec3 s = stands.get(order.get(k));
            Path p = c.getNavigation().createPath(BlockPos.containing(s), 0);
            if (p != null && p.canReach()) {
                this.spot = BlockPos.containing(s);
                c.getNavigation().moveTo(p, HIDE_SPEED);
                return;
            }
        }
    }

    @Override
    public void stop() {
        this.walk.stop();
        this.captain.getNavigation().stop();
        this.captain.endHiding();   // stopped any other way (boarded a boat, engaged, died): the hide must not keep abilities and flank off
        if (this.fallbackInvisible && this.captain.isMirageInvisible()) this.captain.removeEffect(MobEffects.INVISIBILITY);
        this.threat = null;
        this.spot = null;
        this.layout = null;
        this.walking = false;
    }
}
