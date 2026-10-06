// W2 (DESIGN2 s3.3.2): below-deck pathing. Routes a Plunderer UP one deck at a time (walk to a ladder / hatch
// connector, hoist up the shaft, step off onto the upper deck) when its target or rally spot is on a higher deck of
// its own galleon that vanilla pathing cannot reach. Going down stays vanilla (drops, hatch holes, ladder shafts).
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.nav.ShipConnectors;
import com.temog.contraband.content.plunderer.nav.ShipConnectors.Connector;
import com.temog.contraband.content.plunderer.nav.ShipPathNavigation;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

/**
 * Priority 3, registered just before UseCannonBlockGoal: preempts melee (4), restock (5) and idle goals, ties with the
 * cannon and Captain goals without preempting them. Melee runs whenever its path reaches; this goal only takes over
 * when the active path (or one probe) does not reach a destination at least 2 blocks up. One leg per run: on the next
 * eval the destination is either directly reachable (melee takes over) or needs another leg (hold -> gun deck -> main
 * deck). No teleports: the climb is a velocity hoist inside the shaft, so the collision box stays honest.
 */
public class ShipRouteGoal extends Goal {
    private static final int EVAL_INTERVAL = 20;
    private static final int REMEMBER_TICKS = 200;       // last-known-position pursuit (mustSee goals drop at ~60)
    private static final int GIVE_UP_TICKS = 200;
    private static final int MAX_FAILS = 3;
    private static final int BLOCK_COLUMN_TICKS = 400;
    private static final int MAX_PROBES = 4;               // path searches one evaluation may spend on connectors
    private static final int PROBE_BLOCK_TICKS = 100;      // an unreachable connector is skipped this long (others get tried)
    private static final int MAX_SEARCHES_PER_TICK = 6;    // shared by every crew member: bursts are deferred, not dropped
    private static final int WALK_TIMEOUT = 160;
    private static final int WALK_PROGRESS_INTERVAL = 40;
    private static final int WALK_REPATH_INTERVAL = 10;   // a failing re-path is a full search: never every tick
    private static final int EXIT_TIMEOUT = 20;
    private static final double CLIMB_SPEED = 0.2D;       // exactly vanilla ladder speed
    private static final double CENTRE_MAX_STEP = 0.1D;
    private static final double ENTER_RADIUS = 0.8D;      // centre this close to the shaft cell centre = the box overlaps it
    private static final double PROGRESS_MIN_MOVE = 1.0D; // blocks moved per progress window that count as "going somewhere"
    private static final double CENTRED = 0.25D;
    private static final double EXIT_SPEED = 0.15D;
    private static final double OVER_SHAFT = 0.8D;

    private enum Phase { WALK, CLIMB, EXIT }

    private final PlundererEntity mob;

    // Last-known-position memory: survives stop() so the second leg of a two-deck climb still has a destination.
    @Nullable private BlockPos rememberedDest;
    private long rememberedUntil;

    // Current leg.
    @Nullable private Connector leg;
    @Nullable private BlockPos legExit;   // the connector's exit nearest the destination
    @Nullable private BlockPos legDest;
    private Phase phase = Phase.WALK;
    private int phaseTicks;
    private Vec3 lastProgressPos = Vec3.ZERO;
    private int lastProgressNode;
    private long nextRepath;
    private boolean legDone;
    private boolean legFailed;

    // Failure bookkeeping, also kept across stop().
    private final Long2LongOpenHashMap blocked = new Long2LongOpenHashMap();   // column.asLong() -> until tick
    private int failCount;
    private long giveUpUntil;
    private long nextEval;
    private long shipKey = Long.MIN_VALUE;   // blocked is per ship: cleared when the mob's ship changes
    // Probes run on this private navigation: PathNavigation#createPath records every non-null result (even an
    // unreachable partial path) as the navigation's targetPos, and recomputePath() would later re-path to it. No
    // initialiser: it is created lazily, server-side, on the first probe.
    @Nullable private ShipPathNavigation probeNav;

    // Path searches this game tick, over every crew member (main thread only).
    private static long budgetTick = Long.MIN_VALUE;
    private static int budgetUsed;

    public ShipRouteGoal(PlundererEntity mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public boolean canUse() {
        if (!ContrabandConfig.Plunderer.SHIP_PATHING.get()) return false;
        // Every probe below needs canUpdatePath(): on the ground, never airborne (a null path mid-jump is not "unreachable").
        if (!this.mob.isAlive() || this.mob.isPassenger() || this.mob.isInWater() || !this.mob.onGround()) return false;
        if (!(this.mob.level() instanceof ServerLevel level)) return false;
        long now = level.getGameTime();
        if (now < this.nextEval) return false;
        this.nextEval = now + EVAL_INTERVAL + this.mob.getRandom().nextInt(5);   // jitter: a crew never searches in lockstep
        if (now < this.giveUpUntil) return false;

        BlockPos dest = this.destination(now);
        if (dest == null || dest.getY() - this.mob.getBlockY() < 2) return false;
        StructureStart ship = this.mob.getCurrentShip();
        if (ship == null || !ship.getBoundingBox().inflatedBy(2).isInside(dest)) return false;
        long key = ship.getChunkPos().toLong();
        if (key != this.shipKey) {
            this.shipKey = key;
            this.blocked.clear();
        }

        // Direct-path check, on the private probe navigation so the live one (and its targetPos) is never touched.
        Path active = this.mob.getNavigation().getPath();
        if (active != null && !active.isDone()) {
            if (reaches(active, dest)) return false;
            // Active path does not reach (e.g. melee's partial path to the spot under the hatch): a route IS needed.
        } else {
            if (!this.takeSearch(now)) return false;
            Path probe = this.probe().createPath(dest, 1);
            if (probe != null && probe.canReach()) return false;
        }

        if (!this.planLeg(level, ship, dest, now)) return false;
        this.legDest = dest;
        return true;
    }

    /** Rally request (W5 RallyToDeckGoal), else the live target, else its last known position for 10 s. */
    @Nullable
    private BlockPos destination(long now) {
        BlockPos request = this.mob.getRouteRequest();
        if (request != null) return request;
        LivingEntity target = this.mob.getTarget();
        if (target != null && target.isAlive() && !CombatRangePolicy.isAllied(this.mob, target) && !target.isPassenger()) {
            this.rememberedDest = target.blockPosition();
            this.rememberedUntil = now + REMEMBER_TICKS;
            return this.rememberedDest;
        }
        return this.rememberedDest != null && now < this.rememberedUntil ? this.rememberedDest : null;
    }

    private static boolean reaches(Path path, BlockPos dest) {
        if (!path.canReach()) return false;
        Node end = path.getEndNode();
        if (end == null) return false;
        return Math.hypot(end.x - dest.getX(), end.z - dest.getZ()) <= 2.0D && Math.abs(end.y - dest.getY()) <= 1.5D;
    }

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

    private boolean planLeg(ServerLevel level, StructureStart ship, BlockPos dest, long now) {
        int myY = this.mob.getBlockY();
        List<Connector> candidates = new ArrayList<>();
        for (Connector c : ShipConnectors.get(level, ship)) {
            if (Math.abs(c.entry().getY() - myY) > 1) continue;
            if (c.topFeetY() <= myY + 1 || c.topFeetY() > dest.getY() + 1) continue;
            if (this.isBlocked(c.column(), now)) continue;
            candidates.add(c);
        }
        candidates.sort(Comparator.comparingDouble(c -> this.cost(c, dest)));
        // Try the cheapest connectors until one is reachable (or MAX_PROBES searches are spent). An unreachable one is
        // suppressed briefly, so the next evaluation moves on to the ones behind it instead of re-failing the same few.
        int probes = 0;
        for (Connector c : candidates) {
            if (this.atEntry(c)) {
                this.accept(c, dest);
                return true;
            }
            if (probes >= MAX_PROBES) break;
            if (!this.takeSearch(now)) return false;
            probes++;
            // Accuracy 0: the 1-accuracy shortcuts can end a block short of a 1x1 shaft forever.
            Path path = this.probe().createPath(c.entry(), 0);
            if (path != null && path.canReach()) {
                this.accept(c, dest);
                return true;
            }
            this.block(c.column(), now + PROBE_BLOCK_TICKS);
        }
        this.noteFailure(now);
        return false;
    }

    private double cost(Connector c, BlockPos dest) {
        BlockPos exit = c.exitToward(dest);
        return this.hDistToCentre(c.entry())
                + Math.hypot(exit.getX() - dest.getX(), exit.getZ() - dest.getZ())
                + 2.0D * Math.abs(dest.getY() - c.topFeetY());
    }

    private void accept(Connector c, BlockPos dest) {
        this.leg = c;
        this.legExit = c.exitToward(dest);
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

    private void noteFailure(long now) {
        if (++this.failCount >= MAX_FAILS) {
            this.giveUpUntil = now + GIVE_UP_TICKS;
            this.failCount = 0;
        }
    }

    @Override
    public void start() {
        this.phase = Phase.WALK;
        this.phaseTicks = 0;
        this.legDone = false;
        this.legFailed = false;
        this.nextRepath = 0L;
        if (this.leg == null) { this.legFailed = true; return; }
        this.lastProgressPos = this.mob.position();
        this.lastProgressNode = 0;
        PathNavigation nav = this.mob.getNavigation();
        if (this.atEntry(this.leg)) {
            nav.stop();   // already at the entry: drop whatever path the preempted goal left
            return;
        }
        // The walk uses the LIVE navigation (the probes did not), so its targetPos is the entry while the leg runs.
        Path path = nav.createPath(this.leg.entry(), 0);
        if (path == null || !path.canReach()) { this.failLeg(this.leg); return; }
        nav.moveTo(path, 1.0D);
    }

    @Override
    public boolean canContinueToUse() {
        // No destination() requirement: a leg in progress always finishes, so a target lost mid-climb or a cleared
        // rally request never strands the mob half-way up a shaft.
        return !this.legDone && !this.legFailed && this.leg != null
                && this.mob.isAlive() && !this.mob.isPassenger() && !this.mob.isInWater();
    }

    @Override
    public void stop() {
        this.mob.getNavigation().stop();
        this.leg = null;
        this.legExit = null;
        this.legDest = null;
        // blocked, failCount and rememberedDest stay.
    }

    @Override
    public void tick() {
        Connector c = this.leg;
        if (c == null || this.legDone || this.legFailed) return;
        this.phaseTicks++;
        switch (this.phase) {
            case WALK -> this.tickWalk(c);
            case CLIMB -> this.tickClimb(c);
            case EXIT -> this.tickExit(c);
        }
    }

    private void tickWalk(Connector c) {
        BlockPos entry = c.entry();
        if (this.atEntry(c)) {
            // Re-check the cached connector before committing: a ladder a player broke fails at once.
            if (!(this.mob.level() instanceof ServerLevel level) || this.legExit == null
                    || !ShipConnectors.isStillOpen(level, c, this.legExit)) {
                this.failLeg(c);
                return;
            }
            this.mob.getNavigation().stop();
            this.phase = Phase.CLIMB;
            this.phaseTicks = 0;
            return;
        }
        if (this.phaseTicks > WALK_TIMEOUT) { this.failLeg(c); return; }
        PathNavigation nav = this.mob.getNavigation();
        long now = this.mob.level().getGameTime();
        if (nav.isDone() && now >= this.nextRepath) {
            this.nextRepath = now + WALK_REPATH_INTERVAL;
            if (this.takeSearch(now)) nav.moveTo(nav.createPath(entry, 0), 1.0D);
        }
        this.mob.getLookControl().setLookAt(entry.getX() + 0.5D, entry.getY() + 1.0D, entry.getZ() + 0.5D);
        if (this.phaseTicks % WALK_PROGRESS_INTERVAL == 0) {
            // Progress = the path advanced or the mob actually moved, NOT a shorter straight line to the entry (a valid
            // path may first lead away from it). A crawl that never arrives still ends at WALK_TIMEOUT.
            Path path = nav.getPath();
            int node = path == null ? 0 : path.getNextNodeIndex();
            boolean moved = this.mob.position().distanceTo(this.lastProgressPos) >= PROGRESS_MIN_MOVE;
            if (!moved && node <= this.lastProgressNode) { this.failLeg(c); return; }
            this.lastProgressPos = this.mob.position();
            this.lastProgressNode = node;
        }
    }

    private void tickClimb(Connector c) {
        if (this.phaseTicks > 20 + 6 * (c.topFeetY() - c.entry().getY()) || this.fellBack(c)) { this.failLeg(c); return; }
        double ox = c.column().getX() + 0.5D - this.mob.getX();
        double oz = c.column().getZ() + 0.5D - this.mob.getZ();
        double dx = Mth.clamp(ox * 0.5D, -CENTRE_MAX_STEP, CENTRE_MAX_STEP);
        double dz = Mth.clamp(oz * 0.5D, -CENTRE_MAX_STEP, CENTRE_MAX_STEP);
        Vec3 v = this.mob.getDeltaMovement();
        if (Math.hypot(ox, oz) > CENTRED) {
            this.mob.setDeltaMovement(dx, Math.min(v.y, 0.0D), dz);   // centre first, never rise off-centre
        } else {
            // Goal ticks run in serverAiStep, before travel() in the same aiStep, so this 0.2 moves the mob this tick.
            // On a ladder handleOnClimbable keeps it; in a plain hatch hole it is re-set every tick against gravity.
            this.mob.setDeltaMovement(dx, CLIMB_SPEED, dz);
        }
        this.mob.resetFallDistance();
        this.lookAtLegDest();
        if (this.phaseTicks % 6 == 0) {
            this.mob.level().playSound(null, this.mob.getX(), this.mob.getY(), this.mob.getZ(),
                    SoundEvents.LADDER_STEP, SoundSource.HOSTILE, 0.5F, 1.0F);
        }
        if (this.mob.getY() >= c.topFeetY() + 0.05D) {
            this.phase = Phase.EXIT;
            this.phaseTicks = 0;
        }
    }

    private void tickExit(Connector c) {
        if (this.phaseTicks > EXIT_TIMEOUT || this.fellBack(c)) { this.failLeg(c); return; }
        BlockPos exit = this.legExit != null ? this.legExit : c.exit();
        double ex = exit.getX() + 0.5D, ez = exit.getZ() + 0.5D;
        double hx = ex - this.mob.getX(), hz = ez - this.mob.getZ();
        double h = Math.hypot(hx, hz);
        double scale = h > 1.0E-4D ? Math.min(EXIT_SPEED, h) / h : 0.0D;
        double vy = this.mob.getDeltaMovement().y;
        double ox = c.column().getX() + 0.5D - this.mob.getX();
        double oz = c.column().getZ() + 0.5D - this.mob.getZ();
        if (Math.hypot(ox, oz) <= OVER_SHAFT) {
            vy = Math.max(vy, 0.0D);   // still over the shaft: hold it up so it cannot drop back down
            this.mob.resetFallDistance();
        }
        this.mob.setDeltaMovement(hx * scale, vy, hz * scale);
        this.mob.getMoveControl().setWantedPosition(ex, exit.getY(), ez, 1.0D);
        this.lookAtLegDest();
        if (this.mob.onGround() && h <= 0.6D && this.mob.getY() >= c.topFeetY() - 0.5D) {
            this.failCount = 0;
            this.legDone = true;
        }
    }

    /** Ended up below the entry: it fell back down the shaft. */
    private boolean fellBack(Connector c) {
        return this.mob.getY() < c.entry().getY() - 1;
    }

    private void failLeg(Connector c) {
        long now = this.mob.level().getGameTime();
        this.block(c.column(), now + BLOCK_COLUMN_TICKS);
        this.noteFailure(now);
        this.legFailed = true;
    }

    private void lookAtLegDest() {
        if (this.legDest != null)
            this.mob.getLookControl().setLookAt(this.legDest.getX() + 0.5D, this.legDest.getY() + 1.0D, this.legDest.getZ() + 0.5D);
    }

    private double hDistToCentre(BlockPos p) {
        return Math.hypot(p.getX() + 0.5D - this.mob.getX(), p.getZ() + 0.5D - this.mob.getZ());
    }

    /** The mob's box overlaps the shaft cell (centre within ENTER_RADIUS, so a far diagonal corner is not enough) at entry height. */
    private boolean atEntry(Connector c) {
        return this.hDistToCentre(c.entry()) <= ENTER_RADIUS && Math.abs(this.mob.getY() - c.entry().getY()) <= 0.75D;
    }
}
