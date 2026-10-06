// Combat switch (melee <-> cannon), new, no upstream equivalent (LEAD-PLAN-combat-switch.md S1-S3). Sole owner of
// every distance/Y/flying/mounted threshold shared by MeleeAttackGoalWhenInRange, UseCannonBlockGoal and
// UseCannonBoatGoal/MountedCannonAi, so the three goals cannot drift apart. Plunderers only: MeleeAttackGoalWhenInRange
// and UseCannonBlockGoal are Plunderer-only classes already, and the boat-cannon min-range scaling below (S2) is
// itself gated on the shooter being a PlundererEntity, so a Pillager boat gunner (UseCannonBoatGoal is shared with
// PillagerCannonBoatFeature, A3b) always keeps its configured baseline range regardless of this class.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.nav.ShipPathNavigation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

public final class CombatRangePolicy {
    private CombatRangePolicy() {}

    /** S1: PlundererEntity#createAttributes' Attributes.FOLLOW_RANGE (also the path-search budget). */
    public static final double FOLLOW_RANGE = 18.0;

    // S1: target is not a passenger.
    public static final double MELEE_RANGE = 18.0;    // melee starts/continues at <= this
    public static final double CANNON_START = 18.0;   // block cannon starts only when distance > this
    public static final double CANNON_KEEP = 16.0;    // block cannon continues while distance > this, releases at <=

    // S2 (owner): target.isPassenger() (boat, minecart, horse, any vehicle) scales every S1 switch distance by this,
    // re-evaluated every tick so a mount/dismount switches the thresholds live.
    public static final double MOUNTED_SCALE = 0.25;
    public static final double MOUNTED_MELEE_RANGE = MELEE_RANGE * MOUNTED_SCALE;     // 4.5
    public static final double MOUNTED_CANNON_START = CANNON_START * MOUNTED_SCALE;   // 4.5
    public static final double MOUNTED_CANNON_KEEP = CANNON_KEEP * MOUNTED_SCALE;     // 4.0
    /** S2: boat-cannon min range 16 -> 4 (Plunderer shooter + mounted target only; see {@link #boatCannonMinRange}). */
    public static final double MOUNTED_BOAT_CANNON_MIN_RANGE = 4.0;

    /** S3 (owner, BLOCK cannon only): target this many blocks or more BELOW the shooter. */
    public static final double BELOW_DY = 4.0;

    public static boolean isMounted(LivingEntity target) {
        return target != null && target.isPassenger();
    }

    /** S3: shooter.getY() - target.getY() >= 4. A target ABOVE the shooter uses S1/S2 normally.
     *  W2: never "below" when both are aboard the shooter's own galleon (walk down to it, see {@link #isAboardSameShip}). */
    public static boolean isBelow(LivingEntity shooter, LivingEntity target) {
        return shooter.getY() - target.getY() >= BELOW_DY && !isAboardSameShip(shooter, target);
    }

    /**
     * W2: shooter and target both on foot inside the shooter's galleon: walk to it, never cannon your own ship.
     * A "no sky above the target" test was rejected: a player under a 1x1 hatch gets sky light 15 and would stay
     * "below" (a safe spot), and it would change shore behaviour. The ship box is the per-mob cached lookup
     * (PlundererEntity#getCurrentShip, one structure lookup per 40 ticks), so this is a field read per call.
     */
    public static boolean isAboardSameShip(LivingEntity shooter, LivingEntity target) {
        if (!(shooter instanceof PlundererEntity p) || !ContrabandConfig.Plunderer.SHIP_PATHING.get()) return false;
        if (shooter.isPassenger() || target.isPassenger() || target.isInWater()) return false;
        if (!target.onGround() || isFlying(target)) return false;   // flying, gliding or airborne: the box also covers airspace
        BoundingBox box = p.getShipBox();
        return box != null && box.isInside(shooter.blockPosition()) && box.isInside(target.blockPosition());
    }

    /** S3: a Player target with active creative/spectator flight or an open elytra glide. */
    public static boolean isFlying(LivingEntity target) {
        return target instanceof Player player && (player.getAbilities().flying || player.isFallFlying());
    }

    private static boolean belowOrFlying(LivingEntity shooter, LivingEntity target) {
        return isBelow(shooter, target) || isFlying(target);
    }

    private static double meleeRange(LivingEntity shooter, LivingEntity target) {
        // W2: aboard the same galleon a crewman walks the whole hull (ShipPathNavigation's search reach) to a target.
        if (isAboardSameShip(shooter, target)) return ShipPathNavigation.MIN_SEARCH_RANGE;
        return isMounted(target) ? MOUNTED_MELEE_RANGE : MELEE_RANGE;
    }

    private static double cannonStartRange(LivingEntity target) {
        return isMounted(target) ? MOUNTED_CANNON_START : CANNON_START;
    }

    private static double cannonKeepRange(LivingEntity target) {
        return isMounted(target) ? MOUNTED_CANNON_KEEP : CANNON_KEEP;
    }

    /**
     * S1-S3: true only when melee may start or continue - used identically for both (MeleeAttackGoalWhenInRange has
     * no separate start/continue distance). {@code !below && !flying && in melee range} (S3's own wording); a null
     * or dead target is never eligible. W2: the range is 32 when both are aboard the shooter's galleon.
     */
    public static boolean meleeEligible(LivingEntity shooter, LivingEntity target) {
        if (target == null || !target.isAlive()) return false;
        if (belowOrFlying(shooter, target)) return false;
        double range = meleeRange(shooter, target);
        return shooter.distanceToSqr(target) <= range * range;
    }

    /**
     * Gunner rifle gate: alive, not below/flying (the block cannon owns those) and within 18 blocks, the melee band
     * edge, whether or not the target is mounted, so beyond it the cannon logic keeps ownership.
     */
    public static boolean rifleEligible(LivingEntity shooter, LivingEntity target) {
        if (target == null || !target.isAlive()) return false;
        if (belowOrFlying(shooter, target)) return false;
        return shooter.distanceToSqr(target) <= MELEE_RANGE * MELEE_RANGE;
    }

    /**
     * S1/S2 start gate for {@link UseCannonBlockGoal}. S3 override: when the target is below or flying, melee is
     * never eligible for it, so the block-cannon goal may start at any distance (the cannon's own aim limits/
     * solution still decide whether a shot is possible) - the min-range gate below is skipped entirely in that case.
     */
    public static boolean canStartBlockCannon(LivingEntity shooter, LivingEntity target) {
        if (target == null || !target.isAlive()) return false;
        if (isAboardSameShip(shooter, target)) return false;   // W2: never cannon your own ship
        if (belowOrFlying(shooter, target)) return true;
        double range = cannonStartRange(target);
        return shooter.distanceToSqr(target) > range * range;
    }

    /** S1/S2 continue gate for {@link UseCannonBlockGoal}; same S3 any-distance override as {@link #canStartBlockCannon}. */
    public static boolean canContinueBlockCannon(LivingEntity shooter, LivingEntity target) {
        if (target == null || !target.isAlive()) return false;
        if (isAboardSameShip(shooter, target)) return false;   // W2
        if (belowOrFlying(shooter, target)) return true;
        double range = cannonKeepRange(target);
        return shooter.distanceToSqr(target) > range * range;
    }

    /**
     * S2 boat-cannon min range (16 -> 4), scaled only for a {@link PlundererEntity} shooter with a mounted target;
     * every other shooter (a Pillager via PillagerCannonBoatFeature, A3b) keeps {@code baseMinRange} unchanged in
     * every case. Boat cannon is unaffected by S3 (below/flying) per the lead plan.
     */
    public static int boatCannonMinRange(Mob shooter, LivingEntity target, int baseMinRange) {
        if (shooter instanceof PlundererEntity && isMounted(target)) {
            return (int) MOUNTED_BOAT_CANNON_MIN_RANGE;
        }
        return baseMinRange;
    }

    /**
     * SB3 (LEAD-PLAN-shared-boat.md): true when {@code target} rides the very same {@link Boat} as {@code mob} (a
     * co-passenger, e.g. two seats of one boat). {@link MeleeAttackGoalWhenInRange} must never start against one -
     * {@code SeatedMeleeGoal} owns that case (no pathing, hard-stop-aware) instead. Sol review (2026-09-27, C4):
     * scoped to {@link Boat} specifically (not "any shared vehicle") - {@code SeatedMeleeGoal} only ever handles a
     * Boat, so on some other multi-seat vehicle this must fall through to ordinary melee instead of disabling it
     * with no seated replacement able to run.
     */
    public static boolean isCoPassenger(LivingEntity mob, LivingEntity target) {
        return target != null && mob.getVehicle() instanceof Boat && mob.getVehicle() == target.getVehicle();
    }

    /**
     * SB3 (owner ruling Q-SB): never friendly fire. A Plunderer never selects or hits another Plunderer, another
     * Raider (Raider vs Raider), or anything {@link LivingEntity#isAlliedTo} already calls an ally (same team).
     * Used by {@code SeatedMeleeGoal} and {@code BoatSpotterGoal} as a defensive gate: normal target selection
     * (targeting Players/villagers/iron golems only) never hands a Plunderer an allied target in the first place,
     * but a relayed or co-passenger target must never become the exception.
     */
    public static boolean isAllied(Mob mob, LivingEntity target) {
        return target == null || target instanceof Raider || mob.isAlliedTo(target);
    }
}
