// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/entities/goals/BoardBoatGoal.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits). Changes: AT-widened Entity.canAddPassenger/canRide instead of an accessor mixin, a config enable supplier, and the boardable-boat finder exposed as a static helper (B2: SummonBoatGoal reuses it verbatim to decide whether a reserve boat may be summoned).
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.plunderer.PlundererCannonsFeature;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.registry.ContrabandTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;
import java.util.function.BooleanSupplier;

public class BoardBoatGoal extends Goal {

    private static final int MAX_GOAL_TICKS = 20 * 20;
    private static final int REPATH_INTERVAL = 40;
    /** B2: also the radius SummonBoatGoal uses via {@link #findNearestBoardableBoat} to decide a boat is already reachable. */
    public static final double SEARCH_RADIUS = 8;

    private final Mob mob;
    private final double speedModifier;
    private final int tryInterval;
    // crew only hops on boats someone able to steer is already driving
    private final boolean needsCaptain;
    private final BooleanSupplier enabled;   // added: config gate read at canUse time (A2d pattern)
    private int goalTick;
    @Nullable
    private Boat boat;

    public BoardBoatGoal(Mob mob, double speedModifier, int tryInterval) {
        this(mob, speedModifier, tryInterval, false, () -> true);
    }

    public BoardBoatGoal(Mob mob, double speedModifier, int tryInterval, boolean needsCaptain) {
        this(mob, speedModifier, tryInterval, needsCaptain, () -> true);
    }

    public BoardBoatGoal(Mob mob, double speedModifier, int tryInterval, boolean needsCaptain, BooleanSupplier enabled) {
        this.mob = mob;
        this.speedModifier = speedModifier;
        this.tryInterval = tryInterval;
        this.needsCaptain = needsCaptain;
        this.enabled = enabled;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Nullable
    private Boat getNearestBoardableBoat() {
        return findNearestBoardableBoat(this.mob, SEARCH_RADIUS, this.needsCaptain);
    }

    /**
     * B2: static so {@code SummonBoatGoal} can reuse the exact "is a boat already reachable" definition (radius 8,
     * {@code needsCaptain = false}) to decide whether a reserve boat may be summoned, without duplicating the
     * boardability rules below.
     */
    @Nullable
    public static Boat findNearestBoardableBoat(Mob mob, double radius, boolean needsCaptain) {
        List<? extends Boat> list = mob.level().getEntitiesOfClass(
                Boat.class, mob.getBoundingBox().inflate(radius), b -> isBoardable(mob, b, needsCaptain));

        Boat nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (Boat boat : list) {
            double distance = mob.distanceToSqr(boat);
            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearest = boat;
            }
        }
        return nearest;
    }

    private boolean isBoardable(Boat boat) {
        return isBoardable(this.mob, boat, this.needsCaptain);
    }

    private static boolean isBoardable(Mob mob, Boat boat, boolean needsCaptain) {
        // Astra correction C4: mirror AbandonShipGoal's own rejection (dry or grounded boats get abandoned there),
        // applied to both boat selection (getNearestBoardableBoat) and continued boarding (canContinueToUse), so an
        // idle plunderer can't repeatedly board and then immediately abandon the same beached boat.
        if (!boat.isInWater() || boat.onGround()) return false;
        LivingEntity captain = boat.getControllingPassenger();
        // SB1 (LEAD-PLAN-shared-boat.md, owner ruling Q-SB): a Plunderer never rides passively in a player's boat -
        // it only boards one to fight the player already occupying it (boarding to fight, not to hitch a ride).
        if (captain instanceof Player && captain != mob.getTarget()) return false;
        if (needsCaptain) {
            if (captain == null || !captain.getType().is(ContrabandTags.CAN_STEER_BOATS)) return false;
        }
        return hasFreeSeat(mob, boat);
    }

    private static boolean hasFreeSeat(Mob mob, Boat boat) {
        Entity vehicle = boat;   // Boat re-declares canAddPassenger protected (Boat.java:831); call the AT-widened Entity method
        return vehicle.canAddPassenger(mob) && mob.canRide(vehicle);
    }

    @Override
    public boolean canUse() {
        if (!this.enabled.getAsBoolean()) return false;
        if (this.mob.getVehicle() != null) return false;
        if (this.needsCaptain && !this.mob.isInWater()) return false;
        LivingEntity target = this.mob.getTarget();
        boolean selfOrTargetInWater = this.mob.isInWater() || (target != null && (target.isInWater() || seaTarget(target)));
        if (target != null && !selfOrTargetInWater) return false;
        if (this.mob.getRandom().nextInt(this.tryInterval) == 0) {
            this.boat = getNearestBoardableBoat();
            return this.boat != null;
        }
        return false;
    }

    /**
     * W3: a target riding a boat (never isInWater) or swimming far off counts as "in water" for a Plunderer, but
     * only when it is beyond 6 blocks, not a cannon-deck case, and inside the sea leash.
     */
    private boolean seaTarget(LivingEntity target) {
        if (!(this.mob instanceof PlundererEntity p) || !ContrabandConfig.Plunderer.HUNT_AT_SEA.get()) return false;
        if (!PlundererAICommon.isAtSea(target)) return false;
        double dx = target.getX() - p.getX(), dz = target.getZ() - p.getZ();
        if (dx * dx + dz * dz <= 36.0D) return false;
        if (PlundererCannonsFeature.isActive() && CombatRangePolicy.isBelow(p, target)) return false;
        return PlundererAICommon.withinSeaLeash(p, target, PlundererAICommon.SEA_HUNT_LEASH);
    }

    @Override
    public boolean canContinueToUse() {
        return this.enabled.getAsBoolean() && this.mob.getVehicle() == null && this.goalTick < MAX_GOAL_TICKS
                && this.boat != null
                && this.boat.isAlive()
                && isBoardable(this.boat);
    }

    @Override
    public void start() {
        this.mob.getLookControl().setLookAt(this.boat);
        this.mob.getNavigation().moveTo(this.boat, this.speedModifier);
    }

    @Override
    public void stop() {
        this.mob.getNavigation().stop();   // a released mob must not keep walking the stale path to the boat
        this.boat = null;
        this.goalTick = 0;
    }

    @Override
    public void tick() {
        this.goalTick++;
        if (this.mob.closerThan(this.boat, this.boat.getBbWidth() / 2 + this.mob.getBbWidth() / 2)) {
            this.mob.startRiding(this.boat);
            this.boat = null;
        } else if (this.goalTick % REPATH_INTERVAL == 0) {
            this.mob.getNavigation().moveTo(this.boat, this.speedModifier);
        }
    }
}
