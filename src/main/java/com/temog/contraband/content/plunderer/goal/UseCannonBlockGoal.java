// Ported from Supplementaries 3.9.9 common/entities/goals/UseCannonBlockGoal.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.content.plunderer.PlundererCannonsFeature;
import com.temog.contraband.content.plunderer.PlundererCannonsRegistry;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.core.cannon.BlockCannonAdapter;
import com.temog.contraband.core.cannon.CannonClaimManager;
import com.temog.contraband.core.cannon.MobCannonSupply;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.MoveToBlockGoal;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

import static com.temog.contraband.content.plunderer.goal.MountedCannonAi.*;
import static com.temog.contraband.content.plunderer.goal.PlundererAICommon.*;

public class UseCannonBlockGoal extends MoveToBlockGoal {
    private final int searchRange;
    // Combat switch (LEAD-PLAN-combat-switch.md S1-S3): kept for constructor/API compatibility, but no longer read
    // by canUse()/canContinueToUse() - CombatRangePolicy.canStartBlockCannon/canContinueBlockCannon own those
    // thresholds now (fixed CANNON_START/CANNON_KEEP, or their S2/S3 overrides) so they cannot drift from
    // MeleeAttackGoalWhenInRange's melee range.
    private final int minCannonRange;
    private final int maxStayTime;
    private final int maxGoToTime;
    private final int maxTimeWithoutShooting;
    private final int goalInterval;
    private final int shootingCooldownMin;
    private final int shootingCooldownMax;

    private int igniteCannonCooldown;
    private int atCannonTicks;
    private int ticksSinceShot;

    // Galleon rim fix: a cannon that stays ready and aimed but keeps refusing to fire (MountedCannonAi's
    // line-of-fire gate, its aim limits, or no ballistic solution) is dropped and skipped for a while, so the crew
    // switches to another cannon or back to melee instead of camping it. Not ticksSinceShot: that keeps counting
    // through the reload and would abandon every cannon right after a normal shot.
    private static final int MAX_REFUSED_TICKS = 60;
    private static final int REJECTED_CANNON_TICKS = 200;

    private final java.util.Map<BlockPos, Long> rejected = new java.util.HashMap<>();   // refused cannon -> skip-until tick
    private int refusedTicks;
    private boolean giveUp;

    @Nullable
    private BlockCannonAdapter cannon;

    public UseCannonBlockGoal(PathfinderMob mob, double speedModifier, int searchRange) {
        this(
                mob,
                speedModifier,
                searchRange,
                MIN_CANNON_RANGE,
                MAX_STAY_TIME,
                MAX_GO_TO_TIME,
                MAX_TIME_WITHOUT_SHOOTING,
                GOAL_INTERVAL,
                SHOOTING_COOLDOWN_MIN,
                SHOOTING_COOLDOWN_MAX
        );
    }

    public UseCannonBlockGoal(
            PathfinderMob mob,
            double speedModifier,
            int searchRange,
            int minCannonRange,
            int maxStayTime,
            int maxGoToTime,
            int maxTimeWithoutShooting,
            int goalInterval,
            int shootingCooldownMin,
            int shootingCooldownMax
    ) {
        super(mob, speedModifier, searchRange);
        this.searchRange = searchRange;
        this.minCannonRange = minCannonRange;
        this.maxStayTime = maxStayTime;
        this.maxGoToTime = maxGoToTime;
        this.maxTimeWithoutShooting = maxTimeWithoutShooting;
        this.goalInterval = goalInterval;
        this.shootingCooldownMin = shootingCooldownMin;
        this.shootingCooldownMax = shootingCooldownMax;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP, Flag.LOOK));
    }

    @Override
    public double acceptedDistance() {
        return 1.75D;
    }

    @Override
    protected BlockPos getMoveToTarget() {
        return this.blockPos;
    }

    @Override
    protected int nextStartTick(PathfinderMob creature) {
        return reducedTickDelay(this.goalInterval);
    }

    @Override
    public boolean canUse() {
        if (this.mob instanceof PlundererEntity rifleP && rifleP.isRifleTaskActive()) return false;   // exclusive gunner rifle task
        if (!PlundererCannonsFeature.isActive()) return false;
        if (this.mob.isPassenger()
                || !CombatRangePolicy.canStartBlockCannon(this.mob, this.mob.getTarget())) {
            return false;
        }
        // v3 boats: never walk to a cannon for a target inside a galleon's box (the shot would be refused anyway)
        LivingEntity shotTarget = this.mob.getTarget();
        if (shotTarget != null && this.mob instanceof PlundererEntity p && isGalleonUnsafeTarget(p, shotTarget, null)) return false;
        // A target on the water is allocated a cannon at once (the dive/launch goals wait for it), not after the full interval.
        if (shotTarget != null && PlundererAICommon.isAtSea(shotTarget)) this.nextStartTick = Math.min(this.nextStartTick, SEA_TARGET_CHECK_INTERVAL);
        return super.canUse();
    }

    private static final int SEA_TARGET_CHECK_INTERVAL = 20;

    /** The crewman has a target a deck cannon should engage (start gates of the goal itself), loaded or not. */
    public static boolean wantsCannonFor(PlundererEntity p, LivingEntity target) {
        return PlundererCannonsFeature.isActive() && target != null && target.isAlive()
                && CombatRangePolicy.canStartBlockCannon(p, target) && !isGalleonUnsafeTarget(p, target, null);
    }

    /**
     * Cannon-first: whether a cannon this crewman could man right now exists for {@code target} (near-side ordering is
     * findNearestBlock's job). Same start gates and candidate checks as the goal itself; mutates nothing.
     */
    public static boolean hasUsableCannonFor(PlundererEntity p, LivingEntity target) {
        return anyUsableCannon(p, target, null);
    }

    /**
     * owner 2026-10-18: cannon-first for the crewman that owns this goal. Same as {@link #hasUsableCannonFor} but also
     * skips the cannons this goal rejected after refused shots, so a gun that cannot hit no longer pins him on deck.
     */
    public boolean hasUsableCannonNow(LivingEntity target) {
        if (!(this.mob instanceof PlundererEntity p)) return false;
        long now = p.level().getGameTime();
        this.rejected.values().removeIf(until -> now >= until);
        return anyUsableCannon(p, target, this.rejected);
    }

    private static boolean anyUsableCannon(PlundererEntity p, LivingEntity target, @Nullable java.util.Map<BlockPos, Long> skip) {
        if (!wantsCannonFor(p, target) || !(p.level() instanceof ServerLevel level)) return false;
        PoiType usable = PlundererCannonsRegistry.USABLE_CANNON.get();
        return level.getPoiManager()
                .getInRange(holder -> holder.value() == usable, p.blockPosition(), CANNON_SEARCH_RANGE, PoiManager.Occupancy.ANY)
                .map(PoiRecord::getPos)
                .anyMatch(pos -> {
                    if (skip != null && skip.containsKey(pos)) return false;
                    if (!p.isWithinRestriction(pos) || !level.hasChunkAt(pos)) return false;
                    BlockCannonAdapter c = BlockCannonAdapter.of(level, pos);
                    if (c == null) return false;
                    boolean stocked = MobCannonSupply.mobIgnoresFuel(p) ? MobCannonSupply.hasProjectile(c) : c.hasSomeFuelAndProjectile();
                    return !c.isPlayerUsing() && CannonClaimManager.isAvailableTo(c.mountId(), p) && stocked && hasUsableAmmo(c, p)
                            && facesTarget(p, c, target);   // owner 2026-10-18: the across-deck gun is no candidate
                });
    }

    /**
     * owner 2026-10-18: false for a ship cannon on the far side of the deck from the target. MountedCannonAi#isInboardShot
     * refuses every shot from it, so walking to it only ends in a give-up. Bearing in entity yaw convention (0 = +z).
     */
    static boolean facesTarget(PlundererEntity p, BlockCannonAdapter c, LivingEntity target) {
        Vec3 pivot = c.pivotPosition();
        float bearing = (float) (Mth.atan2(-(target.getX() - pivot.x), target.getZ() - pivot.z) * Mth.RAD_TO_DEG);
        return !isInboardShot(p, c, bearing);
    }

    @Override
    public void start() {
        super.start();

        // Upstream never reset these values, permanently wedging a reused goal after its first long run.
        this.atCannonTicks = 0;
        this.ticksSinceShot = 0;
        this.igniteCannonCooldown = 0;
        this.refusedTicks = 0;
        this.giveUp = false;
        this.cannon = null;

        if (this.mob.level() instanceof ServerLevel level) {
            BlockCannonAdapter found = BlockCannonAdapter.of(level, this.blockPos);
            if (found != null && CannonClaimManager.tryClaim(found.mountId(), this.mob)) {
                this.cannon = found;
                found.refreshBallisticData();
            }
        }
    }

    @Override
    public boolean canContinueToUse() {
        if (this.mob instanceof PlundererEntity rifleP && rifleP.isRifleTaskActive()) return false;   // exclusive gunner rifle task
        if (this.giveUp) return false;
        if (!PlundererCannonsFeature.isActive()) return false;
        // Separate from canUse() (S1: "continuation must not call canUse()") - canContinueBlockCannon uses the
        // wider CANNON_KEEP/MOUNTED_CANNON_KEEP threshold, not the start threshold above.
        if (this.mob.isPassenger()
                || !CombatRangePolicy.canContinueBlockCannon(this.mob, this.mob.getTarget())) {
            return false;
        }
        if (this.cannon == null || !this.cannon.isMountValid()) return false;
        if (this.isReachedTarget()
                && this.ticksSinceShot > this.maxTimeWithoutShooting) {
            return false;
        }

        return this.atCannonTicks <= this.maxStayTime
                && this.tryTicks <= this.maxGoToTime
                && this.isValidTarget(this.mob.level(), this.blockPos);
    }

    @Override
    public void stop() {
        super.stop();

        if (this.cannon != null) {
            this.cannon.flushSync(true);
            CannonClaimManager.release(this.cannon.mountId(), this.mob);
            this.cannon = null;
        }
    }

    @Override
    protected boolean findNearestBlock() {
        if (!(this.mob.level() instanceof ServerLevel level)) return false;

        BlockPos origin = this.mob.blockPosition();
        long now = level.getGameTime();
        this.rejected.values().removeIf(until -> now >= until);
        // Prefer the cannon on the target's side: walk distance plus cannon-to-target distance, so the gun across
        // the deck (whose shot would cross the ship) loses to the near-side one.
        LivingEntity target = this.mob.getTarget();
        Vec3 targetPos = target != null && target.isAlive() ? target.position() : null;
        Comparator<BlockPos> order = targetPos != null
                ? Comparator.comparingDouble((BlockPos pos) ->
                        Math.sqrt(pos.distSqr(origin)) + Math.sqrt(pos.distToCenterSqr(targetPos)))
                : Comparator.comparingDouble((BlockPos pos) -> pos.distSqr(origin));
        PoiType usable = PlundererCannonsRegistry.USABLE_CANNON.get();
        List<BlockPos> found = level.getPoiManager()
                .getInRange(
                        holder -> holder.value() == usable,
                        origin,
                        this.searchRange,
                        PoiManager.Occupancy.ANY
                )
                .map(PoiRecord::getPos)
                .filter(pos -> !this.rejected.containsKey(pos))
                .sorted(order)
                .toList();

        for (BlockPos pos : found) {
            if (this.mob.isWithinRestriction(pos)
                    && this.isValidTarget(level, pos)
                    && this.facesLiveTarget(level, pos, target)) {
                this.blockPos = pos;
                return true;
            }
        }
        return false;
    }

    // owner 2026-10-18: never walk to the across-deck gun (see facesTarget); no target or a non-Plunderer keeps the old pick
    private boolean facesLiveTarget(ServerLevel level, BlockPos pos, @Nullable LivingEntity target) {
        if (target == null || !target.isAlive() || !(this.mob instanceof PlundererEntity p)) return true;
        BlockCannonAdapter c = BlockCannonAdapter.of(level, pos);
        return c == null || facesTarget(p, c, target);
    }

    @Override
    protected boolean isValidTarget(LevelReader level, BlockPos pos) {
        if (!(level instanceof ServerLevel serverLevel)
                || !serverLevel.hasChunkAt(pos)) {
            return false;
        }

        BlockCannonAdapter candidate =
                this.cannon != null
                        && this.cannon.blockPos().equals(pos)
                        && this.cannon.isMountValid()
                        ? this.cannon
                        : BlockCannonAdapter.of(serverLevel, pos);

        if (candidate == null) return false;

        // Q-RS: a fuel-ignoring shooter (Plunderer) needs only a loaded projectile; fuel is ignored entirely.
        boolean stockedEnough = MobCannonSupply.mobIgnoresFuel(this.mob)
                ? MobCannonSupply.hasProjectile(candidate)
                : candidate.hasSomeFuelAndProjectile();

        return !candidate.isPlayerUsing()
                && CannonClaimManager.isAvailableTo(candidate.mountId(), this.mob)
                && stockedEnough
                && hasUsableAmmo(candidate, this.mob);
    }

    @Override
    protected void moveMobToBlock() {
        BlockPos target = this.getMoveToTarget();
        this.mob.getNavigation().moveTo(
                target.getX() + 0.5D,
                target.getY(),
                target.getZ() + 0.5D,
                this.speedModifier
        );
    }

    @Override
    public void tick() {
        if (!PlundererCannonsFeature.isActive()) return;

        super.tick();

        BlockCannonAdapter activeCannon = this.cannon;
        if (activeCannon == null || !activeCannon.isMountValid()) return;
        if (!CannonClaimManager.tryClaim(activeCannon.mountId(), this.mob)) return;

        if (this.isReachedTarget()) {
            // S4: re-fetched every tick (never cached across a restock trip or anywhere else) so aimAndShoot always
            // aims at the target's CURRENT position; aim is frozen only while a fuse is burning (see its own
            // isFiring() guard), not while this goal is between shots or was just re-armed by RestockCannonGoal.
            LivingEntity target = this.mob.getTarget();
            if (target != null) {
                this.atCannonTicks++;
                this.ticksSinceShot++;

                if (this.igniteCannonCooldown > 0) {
                    this.igniteCannonCooldown--;
                }

                boolean canShoot = this.igniteCannonCooldown <= 0;
                Vec3 center = activeCannon.pivotPosition();
                Vec3 toTarget = target.position().subtract(center);
                Vec3 toMob = this.mob.position().subtract(center);

                Vec3 targetDirection = toTarget.normalize();
                double dot = targetDirection.dot(toMob.normalize());
                double projectedDistance = toMob.dot(targetDirection);
                boolean between = projectedDistance > 0.0D
                        && projectedDistance < toTarget.length();

                if (dot > 0.6D && between) {
                    this.moveAroundCannon(
                            Direction.getNearest(
                                    -toTarget.x,
                                    -toTarget.y,
                                    -toTarget.z
                            )
                    );
                } else {
                    this.mob.getLookControl().setLookAt(target);
                    // Ready = our own ignite cooldown AND the tile's fuse/cooldown are over (fuse 40 + cooldown 60
                    // by default can outlast the 50-80 tick ignite cooldown); only then does a refusal count.
                    boolean ready = canShoot && !activeCannon.isFiring() && !activeCannon.isOnCooldown();
                    if (aimAndShoot(activeCannon, this.mob, target, canShoot)) {
                        this.igniteCannonCooldown = this.shootCooldown();
                        this.ticksSinceShot = 0;
                        this.refusedTicks = 0;
                    } else if (ready && ++this.refusedTicks > MAX_REFUSED_TICKS) {
                        this.rejected.put(activeCannon.blockPos(), this.mob.level().getGameTime() + REJECTED_CANNON_TICKS);
                        this.giveUp = true;
                    }
                }
            }
        }

        activeCannon.flushSync(false);
    }

    protected void moveAroundCannon(Direction wantedDirection) {
        BlockPos target = this.getMoveToTarget().relative(wantedDirection);
        this.mob.getNavigation().moveTo(
                target.getX() + 0.5D,
                target.getY(),
                target.getZ() + 0.5D,
                this.speedModifier
        );
    }

    private int shootCooldown() {
        return Mth.randomBetweenInclusive(
                this.mob.getRandom(),
                this.shootingCooldownMin,
                this.shootingCooldownMax
        );
    }
}

