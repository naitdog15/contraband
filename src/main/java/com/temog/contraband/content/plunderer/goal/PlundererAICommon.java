// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/entities/goals/PlundererAICommon.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits). Boat constant (A2ab) plus the block-cannon goal-timing constants (A2c); the aiming algorithm and its own constants live in A2d's MountedCannonAi (docs/translation/A2c.md s3.2.2, U1 resolution: MountedCannonAi already existed, so A2c calls it instead of duplicating it here).
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.content.cannonboat.CannonBoatEntity;
import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.plunderer.PlundererEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class PlundererAICommon {
    private PlundererAICommon() {}

    public static boolean canUseReserveBoat(PlundererEntity p) {
        return canUseReserveBoat(p, p.blockPosition());
    }

    static boolean canUseReserveBoat(PlundererEntity p, BlockPos water) {
        return ContrabandConfig.Plunderer.USE_BOATS.get()
                && !p.isBoatLockedOut() && SummonBoatGoal.reserveVariantAvailable(p)
                && SummonBoatGoal.findPlacementSpotFor(p, water) != null;
    }

    /**
     * Boat restock (LEAD-PLAN-r3.md D4; Astra r3 C4): shared by {@link BoatRestockGoal} and
     * {@code PlundererEntity}'s per-tick quiet-window tracker, so both read the exact same definition of
     * "a passenger has a live target".
     */
    public static boolean hasAnyPassengerTarget(CannonBoatEntity boat) {
        for (Entity passenger : boat.getPassengers()) {
            if (passenger instanceof Mob crew) {
                var target = crew.getTarget();
                if (target != null && target.isAlive()) return true;
            }
        }
        return false;
    }

    public static boolean isShipBoundCrew(PlundererEntity mob) {
        return mob.usesCrewBoatAi() && (mob.getShipHomePos() != null || mob.getBoardingShip() != null);
    }

    public static boolean needsSeaBoat(PlundererEntity mob) {
        return mob.getZone() == PlundererZones.PlundererZone.SEAS
                && (mob.getTarget() != null || isShipBoundCrew(mob));
    }

    public static final int TIME_TO_DISMOUNT_BOAT = 15;

    /** SB1 (LEAD-PLAN-shared-boat.md, owner ruling Q-SB): AbandonShipGoal's escape valve - consecutive real server
     * ticks a non-controlling passenger may sit under a Player captain with no live target riding that same boat
     * before it dismounts anyway (closes the "player boat trap" exploit). Counted every real server tick in
     * {@code PlundererEntity#updatePlayerBoatEscapeTracking}, independently of AbandonShipGoal's own canUse() -
     * same anti-under-observation pattern as the reserve-boat/boat-restock counters above. */
    public static final int TIME_TO_LEAVE_PLAYER_BOAT = 100;

    // ---- B1/B2: reserve boat (LEAD-PLAN-reserve-boat.md, owner ruling Q-BOAT 2026-09-27) ----

    /**
     * Wood pool = the wood types actually present in the galleon structure NBT palettes
     * ({@code data/contraband/structures/galleon/*.nbt}, nbtlib palette read 2026-09-27):
     * {@code oak_trapdoor} (galleon, hull_back01-03, hull_mid01-02); {@code spruce_fence}/{@code spruce_trapdoor}/
     * {@code spruce_stairs} (galleon, hull_back02-03, hull_mid01, hull_room01); {@code birch_planks}/
     * {@code birch_slab}/{@code birch_stairs}/{@code stripped_birch_log} (galleon, every hull_* file);
     * {@code jungle_door} (hull_room01 only); {@code dark_oak_door}/{@code dark_oak_fence}/{@code dark_oak_log}/
     * {@code dark_oak_planks}/{@code dark_oak_slab}/{@code dark_oak_stairs}/{@code dark_oak_trapdoor}/
     * {@code dark_oak_wood} (the hull/deck's dominant wood, in nearly every file). No acacia, cherry, mangrove or
     * bamboo block appears anywhere in the palette set. Uniform pick (owner ruling).
     */
    public static final List<Boat.Type> RESERVE_BOAT_WOOD_POOL = List.of(
            Boat.Type.OAK, Boat.Type.SPRUCE, Boat.Type.BIRCH, Boat.Type.JUNGLE, Boat.Type.DARK_OAK);

    /** Owner ruling Q-BOAT: 20% of reserve boats are cannon boats (vetoed back to a plain boat at use time if the
     * cannon-boat feature is off - see SummonBoatGoal). */
    public static final float RESERVE_CANNON_BOAT_CHANCE = 0.2F;

    public static Boat.Type rollReserveWood(RandomSource random) {
        return RESERVE_BOAT_WOOD_POOL.get(random.nextInt(RESERVE_BOAT_WOOD_POOL.size()));
    }

    /** SummonBoatGoal: consecutive real server ticks stranded in water (tracked by PlundererEntity) before a
     * reserve boat may be summoned. */
    public static final int SUMMON_BOAT_MIN_WATER_TICKS = 60;
    /** SummonBoatGoal: horizontal radius (blocks) searched around the plunderer for a placement spot. */
    public static final int SUMMON_BOAT_PLACEMENT_RADIUS = 2;
    /** SummonBoatGoal homeless continuation ("sail to shore"): search radius for the nearest solid land column. */
    public static final int SUMMON_BOAT_SHORE_SEARCH_RADIUS = 48;
    /** SummonBoatGoal homeless continuation: repath throttle while sailing to shore. */
    public static final int SUMMON_BOAT_REPATH_INTERVAL = 40;
    /** SummonBoatGoal homeless continuation: abandon the "sail to shore" continuation after this many ticks. */
    public static final int SUMMON_BOAT_GIVE_UP_TICKS = 600;

    // A2c: UseCannonBlockGoal timing (upstream H/common/entities/goals/PlundererAICommon.java:22,24,26).
    public static final int MAX_STAY_TIME = 1000;
    public static final int MAX_GO_TO_TIME = 1200;
    public static final int GOAL_INTERVAL = 90;

    // New tunable (no upstream equivalent, ai_tweaks-style: see docs/CONVENTIONS.md "tweak categories" exception,
    // no config flag needed): ReturnToShipGoal's outer/inner radii around a structure-spawned plunderer's recorded
    // ship-home position (SpawnEntityWithPassengersFeature#trySpawningAt / PlundererEntity#setShipHome).
    public static final int SHIP_HOME_RETURN_TRIGGER_RADIUS = 48;
    public static final int SHIP_HOME_RESTRICT_RADIUS = 24;
    /** Astra reserve-boat review C4: a rescue return (SummonBoatGoal after a reserve-boat mount) ignores the two
     * radii above and drives all the way in until within this much tighter "docked" distance of home - open water
     * inside SHIP_HOME_RESTRICT_RADIUS is still not a usable landing for a plunderer that was just stranded. */
    public static final int SHIP_HOME_RESCUE_DOCK_RADIUS = 6;

    // Restock (new, no upstream equivalent; LEAD-PLAN.md decision 2): RestockCannonGoal timing/geometry.
    /** Mirrors the literal search range PlundererEntity passes to UseCannonBlockGoal's constructor. */
    public static final int CANNON_SEARCH_RANGE = 20;
    /** Pile search radius from the claimed cannon (LEAD-PLAN.md decision 2, trigger). */
    public static final int CANNONBALL_SEARCH_RANGE = 16;
    /** Throttle for RestockCannonGoal.canUse() (LEAD-PLAN.md decision 2: "throttled ~every 60-90 ticks"). */
    public static final int RESTOCK_GOAL_INTERVAL = 75;
    /** Mirrors MAX_GO_TO_TIME above; give-up threshold per leg (tryTicks resets when a leg is reached/switched). */
    public static final int RESTOCK_MAX_GO_TO_TIME = 1200;
    /** Mirrors UseCannonBlockGoal.acceptedDistance(): block-distance at which a leg's target counts as reached. */
    public static final double RESTOCK_REACH_DISTANCE = 1.75D;

    // Boat restock (new, no upstream equivalent; LEAD-PLAN-r3.md D4): BoatRestockGoal timing/geometry.
    /** All mob passengers of the boat must be target-free this many consecutive ticks before a trip may start. */
    public static final int BOAT_RESTOCK_NO_TARGET_TICKS = 40;
    /** Slot 1 count at/below which a trip is triggered (empty also qualifies). */
    public static final int BOAT_RESTOCK_LOW_AMMO_THRESHOLD = 4;
    /** Slot 1 count a trip refills up to. */
    public static final int BOAT_RESTOCK_REFILL_TARGET = 8;
    /** contraband:cannonball_pile POI search radius around the plunderer's ShipHomePos (fallback: the boat). */
    public static final int BOAT_RESTOCK_PILE_SEARCH_RANGE = 48;
    /** Horizontal radius (blocks) around a candidate pile searched for an adjacent open-water berth cell. */
    public static final int BOAT_RESTOCK_WATERSIDE_RADIUS = 2;
    /** Repath throttle while sailing to the berth. */
    public static final int BOAT_RESTOCK_REPATH_INTERVAL = 40;
    /** Abandon the trip after this many ticks without arriving at the berth. */
    public static final int BOAT_RESTOCK_GIVE_UP_TICKS = 400;
    /** Cooldown before a new trip may be selected after this goal stops (arrival, give-up, or an interruption alike). */
    public static final int BOAT_RESTOCK_RETRY_DELAY = 100;
    /** Block-distance from the pile at which the docked boat may transfer. */
    public static final double BOAT_RESTOCK_REACH_DISTANCE = 2.5D;
    /** Boat horizontal speed-squared below which it counts as "nearly stationary" for a transfer. */
    public static final double BOAT_RESTOCK_STATIONARY_SPEED_SQR = 0.0025D;

    /**
     * The nearest open-water cell (source block, air above) within {@link #BOAT_RESTOCK_WATERSIDE_RADIUS} blocks
     * horizontally of {@code pilePos}, at the pile's own Y or one below. Shared by {@link BoatRestockGoal} (the
     * boat's berth to sail to) and {@link #isWatersidePile} (the "is this the boat loading station" predicate used
     * to make {@link RestockCannonGoal} skip it - lead review of round 3). Null when no such cell exists, e.g. a
     * deck pile.
     */
    @Nullable
    public static BlockPos findWatersideCell(Level level, BlockPos pilePos) {
        BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        BlockPos best = null;
        double bestDistSqr = Double.MAX_VALUE;
        int r = BOAT_RESTOCK_WATERSIDE_RADIUS;

        for (int dy = 0; dy >= -1; dy--) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    if (dx * dx + dz * dz > r * r) continue;
                    probe.setWithOffset(pilePos, dx, dy, dz);
                    if (!level.getFluidState(probe).is(FluidTags.WATER) || !level.getFluidState(probe).isSource()) continue;
                    if (!level.getBlockState(probe.above()).isAir()) continue;
                    double d = probe.distSqr(pilePos);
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
     * RestockCannonGoal (extra, lead review of round 3): true when {@code pilePos} is a waterside pile - the boat
     * loading station (D2), not a deck pile - so a block-restocking Plunderer skips it and leaves it for
     * BoatRestockGoal.
     */
    public static boolean isWatersidePile(Level level, BlockPos pilePos) {
        return findWatersideCell(level, pilePos) != null;
    }

    // ---- W3: hunting villagers at sea ----

    /** W3: "at sea" = riding a floating Boat, or swimming in water (boat passengers never report isInWater). */
    public static boolean isAtSea(LivingEntity e) {
        if (e.getVehicle() instanceof Boat boat) return boat.isInWater();
        return e.isInWater() && e.level().getFluidState(e.blockPosition().below()).is(FluidTags.WATER);
    }

    public static final int SEA_HUNT_LEASH = 64;        // horizontal blocks from ShipHomePos
    public static final int SEA_HUNT_LEASH_KEEP = 72;   // hysteresis for canContinueToUse

    /** W3: no ship home means no leash (FOLLOW/spyglass range caps it); else target within radius of the home centre. */
    public static boolean withinSeaLeash(PlundererEntity mob, LivingEntity target, int radius) {
        BlockPos home = mob.getShipHomePos();
        if (home == null) return true;
        double dx = target.getX() - (home.getX() + 0.5D);
        double dz = target.getZ() - (home.getZ() + 0.5D);
        return dx * dx + dz * dz <= (double) radius * radius;
    }

    /** Sight lost for this long (ticks) ends a sea chase. */
    public static final int SEA_CHASE_LOST_TICKS = 200;

    /**
     * Owner rule: a crewman out after a target at sea keeps at it (it never heads back to the ship) until the target
     * is too far from the ship, lost from sight, or unreachable (BoatPursuitGoal gave up: not closing in).
     */
    public static boolean seaChaseHolds(PlundererEntity mob) {
        if (!hasSeaChaseTarget(mob)) return false;
        if (mob.getTicksSinceTargetSeen() > SEA_CHASE_LOST_TICKS) return false;
        return mob.level().getGameTime() >= mob.getSeaPursuitGiveUpUntil();
    }

    /** A live target at sea (swimming or in a boat) inside the keep leash: a sea chase, not a reason to head home. */
    public static boolean hasSeaChaseTarget(PlundererEntity mob) {
        LivingEntity target = mob.getTarget();
        return target != null && target.isAlive() && (isAtSea(target) || target.isInWater())
                && withinSeaLeash(mob, target, SEA_HUNT_LEASH_KEEP);
    }
}
