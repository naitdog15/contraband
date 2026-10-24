// New goal, no upstream equivalent (docs/impl/cannon-restock/water-analyses.json: Supplementaries never summons a
// boat on water contact, only raid-time NavalRaidSpawner, which the owner dropped). LEAD-PLAN-reserve-boat.md B2:
// places the per-Plunderer reserve boat (PlundererEntity, B1) once stranded in water with no boat already
// reachable, then - for a homeless (spawn-egg/spawner/command) Plunderer only - keeps steering it to the nearest
// shore; a structure-spawned crew member ends this goal right after mounting and lets ReturnToShipGoal sail it home.
//
// Astra reserve-boat review (docs/impl/cannon-restock/, 2026-09-27), applied here:
// - C1: fitsBoat/placement now uses the fluid's real surface height (FluidState#getHeight), not a flat block-Y+1,
//   and checks a bottom-anchored box (EntityDimensions#makeBoundingBox) instead of a vertically centered one that
//   extended below the water surface and missed the boat's real upper half. start() revalidates against the actual
//   spawned boat's own getBoundingBox() immediately before insertion.
// - C2: start() now checks addFreshEntity()/startRiding()'s return values - a rejected insertion no longer spends
//   the reserve or attempts to mount an absent entity, and a rejected mount no longer counts as a successful helm
//   acquisition (the rejected placement is discarded and remains available to summon).
// - C3: the homeless continuation now dismounts explicitly (stopRiding()) the moment it reaches its own validated
//   landing, instead of relying on AbandonShipGoal (which has no shore-proximity condition of its own and would
//   otherwise leave a floating, navigation-cleared boat holding its passenger indefinitely). The landing itself is
//   now a paired hull-accessible water berth + adjacent supported cell (findLandingBerth), not an arbitrary elevated
//   WORLD_SURFACE column a boat could never actually sail up to.
// - C5: the shore trip is now resumable - PlundererEntity#pendingShoreBerth persists the target across a goal
//   interruption (e.g. combat taking the MOVE flag, which calls stop() here) and a save/reload, and canUse()/start()
//   pick a pending trip back up before considering a fresh summon.
// - C7: requiresUpdateEveryTick() now returns true - without it Mob#serverAiStep only ticks this goal on every OTHER
//   real server tick, silently doubling the real-time length of both SUMMON_BOAT_REPATH_INTERVAL and
//   SUMMON_BOAT_GIVE_UP_TICKS.
// - C8: the first sailing path is no longer requested inside start(); PlundererEntity#updateBoatControls only swaps
//   this.navigation to the boat navigation in customServerAiStep(), which runs AFTER goalSelector.tick() in the same
//   server tick as start() - a moveTo() call there used the stale land navigation (silently discarded) and still
//   armed the repath delay. tick() now waits for getNavigation() to actually be a BoatPathNavigation first.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.config.ContrabandConfig;

import com.temog.contraband.content.cannonboat.CannonBoatEntity;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.OwnedBoatEvents;
import com.temog.contraband.content.plunderer.control.BoatPathNavigation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;

/**
 * Priority 2 goal (same band as {@link BoardBoatGoal}): its own {@code canUse()} already requires no boat within
 * {@link BoardBoatGoal}'s own reach ({@link BoardBoatGoal#findNearestBoardableBoat}), so which of the two the
 * {@code GoalSelector} happens to evaluate first at a shared priority is irrelevant (LEAD-PLAN-reserve-boat.md B2).
 */
public class SummonBoatGoal extends Goal {

    private static final double SPEED_MODIFIER = 1.0D;

    private final PlundererEntity plunderer;
    private final BooleanSupplier useBoatsEnabled;   // ContrabandConfig.Plunderer.USE_BOATS, read lazily (A2d pattern)

    @Nullable private BlockPos placementSpot;   // set by canUse(), consumed by start()
    @Nullable private Boat boat;
    @Nullable private BlockPos shoreTarget;   // homeless continuation: the water berth to sail to (Astra C3)
    private boolean sailingHome;   // true only for a homeless plunderer's "sail to shore" continuation
    private int ticksUntilRepath;
    private int giveUpTicks;

    public SummonBoatGoal(PlundererEntity plunderer, BooleanSupplier useBoatsEnabled) {
        this.plunderer = plunderer;
        this.useBoatsEnabled = useBoatsEnabled;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (this.plunderer.isRifleTaskActive()) return false;   // exclusive gunner rifle task
        if (!this.plunderer.usesCrewBoatAi()) return false;   // v3 boats: the Plunderlord has his own boat behaviour
        // Astra C5: resume an interrupted/reloaded "sail to shore" trip before considering a fresh summon - the
        // reserve is already placed and the plunderer is already a passenger, so none of the checks below would ever
        // pass for it again.
        if (PlundererAICommon.isShipBoundCrew(this.plunderer)) this.plunderer.clearPendingShoreTrip();
        if (this.plunderer.hasPendingShoreTrip()) {
            if (this.plunderer.getControlledVehicle() instanceof Boat) return true;
            this.plunderer.clearPendingShoreTrip();   // the boat was lost while this goal wasn't running
            return false;
        }
        if (this.plunderer.isBoatLockedOut()) return false;   // v3 boats: just climbed out of a boat
        if (!this.useBoatsEnabled.getAsBoolean()) return false;
        if (!PlundererAICommon.canUseReserveBoat(this.plunderer)) return false;
        if (this.plunderer.isPassenger()) return false;
        if (!this.plunderer.isInWater()) return false;
        // A launch chase or sea combat/ship return needs no stranded wait.
        boolean chase = this.plunderer.hasBoatChaseRequest() || PlundererAICommon.needsSeaBoat(this.plunderer);
        int minTicks = chase || this.plunderer.getZone() == PlundererZones.PlundererZone.SEAS ? 0 : PlundererAICommon.SUMMON_BOAT_MIN_WATER_TICKS;
        if (this.plunderer.getInWaterTicks() < minTicks) return false;
        // Reuse BoardBoatGoal's own finder/radius verbatim: if a boat is already reachable, board it instead of
        // placing the reserve boat.
        double reachRadius = chase ? BoardBoatGoal.CHASE_SEARCH_RADIUS : BoardBoatGoal.SEARCH_RADIUS;
        if (BoardBoatGoal.findNearestBoardableBoat(this.plunderer, reachRadius, false) != null) {
            return false;
        }
        BlockPos spot = findPlacementSpotFor(this.plunderer);
        if (spot == null) return false;
        this.placementSpot = spot;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        if (this.plunderer.isRifleTaskActive()) return false;   // exclusive gunner rifle task
        if (this.boat == null || !this.boat.isAlive()) return false;
        if (this.plunderer.getControlledVehicle() != this.boat) {
            this.plunderer.clearPendingShoreTrip();   // Astra C5: lost the boat - drop the resumable state too
            return false;
        }
        // Galleon crew (has a recorded ship home): end right after mounting - ReturnToShipGoal (priority 7) takes
        // over. Homeless plunderer: keep steering to shore until it arrives (tick() dismounts it directly, Astra
        // C3), it gives up, or it loses the boat.
        if (PlundererAICommon.isShipBoundCrew(this.plunderer)) {
            this.plunderer.clearPendingShoreTrip();
            return false;
        }
        if (!this.sailingHome) return false;
        if (this.shoreTarget == null) return false;
        if (this.giveUpTicks > PlundererAICommon.SUMMON_BOAT_GIVE_UP_TICKS) {
            this.plunderer.clearPendingShoreTrip();   // Astra C5: a deliberate timeout also clears the resumable state
            return false;
        }
        return true;
    }

    @Override
    public void start() {
        if (this.plunderer.hasPendingShoreTrip()) {
            // Astra C5: resuming - the plunderer is already riding the boat from an earlier, interrupted run.
            this.boat = this.plunderer.getControlledVehicle() instanceof Boat b ? b : null;
            this.shoreTarget = this.plunderer.getPendingShoreBerth();
            this.sailingHome = this.boat != null && this.shoreTarget != null;
            this.ticksUntilRepath = 0;
            this.giveUpTicks = 0;
            return;
        }

        boolean chase = this.plunderer.hasBoatChaseRequest();
        BlockPos spot = this.placementSpot;
        this.placementSpot = null;
        if (spot == null || !(this.plunderer.level() instanceof ServerLevel serverLevel)) return;

        Boat.Type wood = this.plunderer.getReserveBoatWood();
        if (wood == null) wood = Boat.Type.OAK;   // defensive; canUse() already required hasUnspentReserveBoat()
        if (!reserveVariantAvailable(this.plunderer)) return;
        boolean cannon = this.plunderer.isReserveBoatCannon();

        Deploy deployed = deployBoat(this.plunderer, spot, wood, cannon);
        // A rejected placement or mount leaves the allocation available.
        if (deployed.placed() == null) return;

        if (!deployed.mounted()) {
            deployed.placed().discard();
            this.plunderer.rejectReserveBoatPlacement();
            this.boat = null;
            return;
        }
        Boat candidate = deployed.placed();
        this.plunderer.markReserveBoatPlaced(candidate);
        this.boat = candidate;

        if (chase && !PlundererAICommon.isShipBoundCrew(this.plunderer)) {
            // v3 boats: a launch is not a rescue - no rescue return, no shore trip. canContinueToUse ends this goal
            // (sailingHome false) and BoatPursuitGoal takes the boat.
            this.plunderer.clearBoatChaseRequest();
            this.sailingHome = false;
            this.ticksUntilRepath = 0;
            this.giveUpTicks = 0;
            return;
        }

        this.plunderer.clearBoatChaseRequest();
        this.sailingHome = !PlundererAICommon.isShipBoundCrew(this.plunderer);
        if (!this.sailingHome) {
            // Astra C4: hand off to ReturnToShipGoal regardless of its ordinary trigger/restrict radii - a rescue
            // can start well inside both and still be stranded in open water beside the galleon.
            this.plunderer.requestRescueReturn();
        } else {
            // Astra C3: pair a hull-accessible water berth with an adjacent, supported, collision-free landing cell
            // instead of an arbitrary elevated WORLD_SURFACE column a boat could never actually reach.
            BlockPos berth = findLandingBerth(serverLevel, candidate.blockPosition(),
                    PlundererAICommon.SUMMON_BOAT_SHORE_SEARCH_RADIUS);
            if (berth != null) {
                this.shoreTarget = berth;
                this.plunderer.setPendingShoreTrip(berth);   // Astra C5: survives interruption/reload from here on
            }
        }
        this.ticksUntilRepath = 0;
        this.giveUpTicks = 0;
    }

    @Override
    public void stop() {
        this.plunderer.getNavigation().stop();
        this.boat = null;
        this.shoreTarget = null;
        this.sailingHome = false;
        this.ticksUntilRepath = 0;
        this.giveUpTicks = 0;
        // Astra C5: deliberately NOT clearing PlundererEntity's pendingShoreBerth/rescueReturnRequested here - those
        // persist through an ordinary interruption (e.g. combat taking the MOVE flag) and a save/reload, and are
        // cleared only at the specific points above (arrival, give-up, lost boat) or by ReturnToShipGoal itself
        // reaching the rescue dock radius.
    }

    // Astra C7: without this, Mob#serverAiStep only ticks a goal on every OTHER real server tick, which silently
    // doubled the real-time length of both SUMMON_BOAT_REPATH_INTERVAL and SUMMON_BOAT_GIVE_UP_TICKS below.
    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        if (!this.sailingHome || this.shoreTarget == null) return;   // galleon crew: nothing left to drive here
        this.giveUpTicks++;
        if (hasReachedShore()) {
            // Astra C3: dismount explicitly at our own validated landing instead of relying on AbandonShipGoal,
            // which has no shore-proximity condition of its own (its own triggers are dry/grounded/stuck-pathing)
            // and would otherwise leave a floating, navigation-cleared boat holding its passenger indefinitely.
            this.plunderer.clearPendingShoreTrip();
            var vehicle = this.plunderer.getVehicle();
            this.plunderer.stopRiding();
            this.plunderer.stowOwnedBoat(vehicle);
            return;
        }
        // Astra C8: PlundererEntity#updateBoatControls only swaps this.navigation to the boat navigation inside
        // customServerAiStep(), which runs AFTER goalSelector.tick() in the same server tick as start() - requesting
        // a path here before that swap would silently use the stale land navigation (discarded) while still arming
        // the repath delay, doubling the real wait before the first real path. Wait for the actual swap instead.
        if (!(this.plunderer.getNavigation() instanceof BoatPathNavigation)) return;
        if (this.ticksUntilRepath > 0) {
            this.ticksUntilRepath--;
            return;
        }
        repath();
    }

    private void repath() {
        BlockPos shore = this.shoreTarget;
        if (shore == null) return;
        this.plunderer.getNavigation().moveTo(shore.getX() + 0.5D, shore.getY(), shore.getZ() + 0.5D, SPEED_MODIFIER);
        this.ticksUntilRepath = PlundererAICommon.SUMMON_BOAT_REPATH_INTERVAL;
    }

    private boolean hasReachedShore() {
        Boat currentBoat = this.boat;
        if (currentBoat == null) return true;
        if (currentBoat.onGround()) return true;
        return this.shoreTarget != null && currentBoat.position().closerThan(Vec3.atCenterOf(this.shoreTarget), 2.0D);
    }

    static boolean reserveVariantAvailable(PlundererEntity p) {
        return p.hasUnspentReserveBoat() && (!p.isReserveBoatCannon()
                || (CannonBoatEntity.isFeatureEnabled() && ContrabandConfig.Plunderer.USE_CANNON_BOATS.get()));
    }

    /**
     * A water-surface cell (source or flowing, air above) within
     * {@link PlundererAICommon#SUMMON_BOAT_PLACEMENT_RADIUS} blocks horizontally of the plunderer that fits a
     * boat's bounding box without colliding (LEAD-PLAN-reserve-boat.md B2). This is a coarse pre-filter only - the
     * actual boat that gets spawned is re-validated against its own real getBoundingBox() in start() (Astra C1).
     */
    @Nullable
    public static BlockPos findPlacementSpotFor(PlundererEntity p) {   // v3 boats: static so the Plunderlord lane can reuse it
        return findPlacementSpotFor(p, p.blockPosition());
    }

    @Nullable
    static BlockPos findPlacementSpotFor(PlundererEntity p, BlockPos origin) {
        Level level = p.level();
        int r = PlundererAICommon.SUMMON_BOAT_PLACEMENT_RADIUS;
        BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        BlockPos best = null;
        double bestDistSqr = Double.MAX_VALUE;

        // A swimmer floats with its feet about a block under the surface, so the surface cell (water, air above) can sit
        // above blockPosition(); scan a short column instead of the origin's own Y only.
        for (int dy = 2; dy >= -1; dy--) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (dx * dx + dz * dz > r * r) continue;
                    probe.setWithOffset(origin, dx, dy, dz);
                    if (!level.getFluidState(probe).is(FluidTags.WATER)) continue;
                    if (!level.getBlockState(probe.above()).isAir()) continue;
                    if (!fitsBoat(level, probe)) continue;
                    double d = probe.distSqr(origin);
                    if (d < bestDistSqr) {
                        bestDistSqr = d;
                        best = probe.immutable();
                    }
                }
            }
        }
        return best;
    }

    /**
     * v3 boats: {@code placed} is null when nothing was added to the world; {@code placed != null && !mounted} means the
     * boat is in the world but the rider is not in the controlling seat; the caller handles rejection.
     */
    public record Deploy(@Nullable Boat placed, boolean mounted) {}

    /**
     * Places a boat at {@code spot} (a water cell from {@link #findPlacementSpotFor}) and seats {@code p} in it. Does NOT
     * claim the reserve boat: the crew goal records ownership after mounting, the Plunderlord never does.
     * Works with {@code cannon = false}. The caller decides whether a cannon boat is allowed.
     */
    public static Deploy deployBoat(PlundererEntity p, BlockPos spot, Boat.Type wood, boolean cannon) {
        if (!(p.level() instanceof ServerLevel serverLevel)) return new Deploy(null, false);
        // Astra C1: place at the fluid's real surface height (flowing water can sit well under a full block), not a
        // flat block-Y+1, and validate the boat that will actually be spawned - its own getBoundingBox(), positioned
        // exactly where it will be inserted (Astra C1: makeBoundingBox anchors Y at the bottom, matching how the
        // entity itself is positioned; the old check used a vertically centered box that dipped below the surface).
        double surfaceY = spot.getY() + serverLevel.getFluidState(spot).getHeight(serverLevel, spot);
        double x = spot.getX() + 0.5D, z = spot.getZ() + 0.5D;
        Boat candidate = cannon ? new CannonBoatEntity(serverLevel, x, surfaceY, z) : new Boat(serverLevel, x, surfaceY, z);
        candidate.setVariant(wood);
        candidate.setYRot(p.getYRot());
        candidate.yRotO = candidate.getYRot();
        if (!serverLevel.noCollision(candidate, candidate.getBoundingBox())) return new Deploy(null, false);   // Astra C1: revalidate just before insertion

        p.swing(InteractionHand.MAIN_HAND);
        serverLevel.gameEvent(p, GameEvent.ENTITY_PLACE, spot);
        p.playSound(SoundEvents.GENERIC_SPLASH, 1.0F, 1.0F);

        // Astra C2: a rejected insertion (e.g. a cancelled EntityJoinLevelEvent) must not attempt to mount an entity
        // that isn't in the world.
        if (p.usesCrewBoatAi()) candidate.getPersistentData().putUUID(
                OwnedBoatEvents.OWNER_TAG, p.getUUID());
        if (!serverLevel.addFreshEntity(candidate)) return new Deploy(null, false);
        boolean mounted = p.startRiding(candidate) && p.getControlledVehicle() == candidate;
        return new Deploy(candidate, mounted);
    }

    private static boolean fitsBoat(Level level, BlockPos waterPos) {
        // Astra C1: EntityDimensions#makeBoundingBox anchors Y at the box's BOTTOM (EntityDimensions.java:21-25) -
        // mirror that here instead of a vertically centered box, which extended below the water surface into
        // whatever sits under it and missed the boat's actual upper half. Height comes from the fluid's real surface
        // (FluidState#getHeight), not a flat +1, so flowing (non-full-height) water is checked at its true level.
        EntityDimensions dims = EntityType.BOAT.getDimensions();
        FluidState fluid = level.getFluidState(waterPos);
        double y = waterPos.getY() + fluid.getHeight(level, waterPos);
        AABB box = dims.makeBoundingBox(waterPos.getX() + 0.5D, y, waterPos.getZ() + 0.5D);
        return level.noCollision(box);
    }

    /**
     * Astra C3: a hull-accessible water berth paired with an adjacent, supported, collision-free landing cell for
     * the plunderer to step onto - not an arbitrary elevated {@code WORLD_SURFACE} column a boat could never
     * actually sail up to. Searched at the boat's own Y (a coastline's water and its beach sit at the same level)
     * within {@code radius} blocks horizontally; returns the water cell to sail to, or null if none qualifies.
     */
    @Nullable
    static BlockPos findLandingBerth(ServerLevel level, BlockPos origin, int radius) {   // package-private since v3 boats (RopeBoardingGoal's shore backstop)
        BlockPos.MutableBlockPos waterProbe = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos landProbe = new BlockPos.MutableBlockPos();
        BlockPos best = null;
        double bestDistSqr = Double.MAX_VALUE;
        int y = origin.getY();

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                int distSqr = dx * dx + dz * dz;
                if (distSqr > radius * radius || distSqr >= bestDistSqr) continue;
                waterProbe.set(origin.getX() + dx, y, origin.getZ() + dz);
                if (!level.getFluidState(waterProbe).is(FluidTags.WATER)) continue;
                if (!level.getBlockState(waterProbe.above()).isAir()) continue;
                for (Direction dir : Direction.Plane.HORIZONTAL) {
                    landProbe.setWithOffset(waterProbe, dir);
                    if (!level.getFluidState(landProbe).isEmpty()) continue;   // must be dry, not more water
                    if (!level.getBlockState(landProbe).isAir()) continue;
                    if (!level.getBlockState(landProbe.above()).isAir()) continue;
                    BlockPos below = landProbe.below();
                    if (!level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) continue;
                    bestDistSqr = distSqr;
                    best = waterProbe.immutable();
                    break;
                }
            }
        }
        return best;
    }
}
