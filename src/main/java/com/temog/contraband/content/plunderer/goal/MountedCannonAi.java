// Ported from Supplementaries 3.9.9 common/entities/goals/PlundererAICommon.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.core.cannon.CannonFireService;
import com.temog.contraband.core.cannon.CannonMount;
import com.temog.contraband.core.cannon.MobCannonSupply;
import com.temog.contraband.core.cannon.ballistics.BallisticTrajectory3D;
import com.temog.contraband.core.cannon.ballistics.Ballistics;
import com.temog.contraband.core.cannon.ballistics.ShootingMode;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.phys.Vec3;

public final class MountedCannonAi {
    private MountedCannonAi() {}

    public static final int MAX_USE_CANNON_BOAT = 20 * 15;
    public static final int MAX_TIME_WITHOUT_SHOOTING = 300;
    public static final int MIN_CANNON_RANGE = 16;
    public static final int SHOOTING_COOLDOWN_MIN = 50;
    public static final int SHOOTING_COOLDOWN_MAX = 80;

    private static final float AIM_TOLERANCE_DEG = 0.5F;

    public static boolean aimAndShoot(
            CannonMount cannon,
            Mob shooter,
            LivingEntity target,
            boolean canShoot
    ) {
        // C4 (Astra consult): once a fuse is burning, do not keep rewriting its power/aim - Supplementaries reads
        // the tile's *current* power/yaw/pitch only when the fuse ends, so a shooter that stays in aimAndShoot's
        // per-tick loop while isFiring() would otherwise retarget an already-ignited shot (changing how much fuel
        // it needs, or where it points) out from under it.
        // Plunderers keep tracking the target through the cooldown (owner S4: aim is frozen only while a fuse burns);
        // Pillagers keep the earlier early return. Ignition during cooldown is still refused below.
        if (cannon.isFiring() || (!(shooter instanceof PlundererEntity) && cannon.isOnCooldown())) return false;

        Vec3 origin = cannon.pivotPosition();
        Vec3 targetLocation = target.position();
        float distance = (float) targetLocation.distanceTo(origin);

        int power;
        if (distance > 64.0F) {
            power = 4;
        } else if (distance > 32.0F) {
            power = 3;
        } else if (distance > 16.0F) {
            power = 2;
        } else {
            power = 1;
        }

        // Predict movement using the same distance-scaled lead as the upstream Plunderer AI.
        targetLocation = targetLocation
                .add(target.getDeltaMovement().scale(distance * 0.2D))
                .add(0.0D, 0.6D, 0.0D);

        // Q-RS (owner, LEAD-PLAN decision 1): a fuel-ignoring shooter (Plunderer) is never clamped down to what
        // fuel can currently afford; canBeFiredBy()/fire() below permit ignition on projectile alone, and the fuel
        // deficit for whatever power is set here is covered right at fuse completion (C3, Astra consult - see
        // MobCannonSupply).
        boolean ignoresFuel = MobCannonSupply.mobIgnoresFuel(shooter);
        if (!ignoresFuel) {
            power = Math.min(power, cannon.maxAffordablePowerLevel());
        }
        if (power < CannonMount.MIN_POWER) return false;
        cannon.setPowerLevel(power);

        CannonMount.AimLimits limits = cannon.aimLimits();
        BallisticTrajectory3D solution = Ballistics.solve(
                origin,
                targetLocation,
                cannon.ballisticData(),
                cannon.firePower(),
                ShootingMode.DOWN,
                limits.minPitch(),
                limits.maxPitch()
        );
        if (solution == null) return false;

        float wantedYaw = solution.yaw() * Mth.RAD_TO_DEG;
        float wantedPitch = solution.trajectory().pitch() * Mth.RAD_TO_DEG;
        cannon.setAim(wantedYaw, wantedPitch);

        if (!canShoot || cannon.isOnCooldown()) return false;

        // Read the restrained aim back from the mount; an unreachable yaw or pitch must not fire.
        if (Math.abs(Mth.wrapDegrees(cannon.aimYaw() - wantedYaw)) > AIM_TOLERANCE_DEG
                || Math.abs(cannon.aimPitch() - wantedPitch) > AIM_TOLERANCE_DEG) {
            return false;
        }

        Vec3 hitLocation = solution.trajectory().getHitLocation(
                origin,
                cannon.aimYaw() * Mth.DEG_TO_RAD
        );
        if (hitLocation.distanceTo(targetLocation) < 0.1D) {
            // Q-RS: canBeFiredBy()/fire() permit a fuel-ignoring shooter to ignite on projectile alone (no real
            // fuel required yet); a no-op distinction for every other shooter (Pillagers A3b, players), who still
            // need real fuel up front as before.
            if (cannon.canBeFiredBy(shooter) && cannon.fire(shooter)) {
                if (shooter instanceof Raider raider) {
                    raider.playSound(raider.getCelebrateSound(), 2.5F, 1.0F);
                }
                return true;
            }
        }

        return false;
    }

    /** Q-RS: a fuel-ignoring shooter (Plunderer) only needs a usable projectile; fuel is ignored entirely. */
    public static boolean hasUsableAmmo(CannonMount cannon, Mob shooter) {
        if (MobCannonSupply.mobIgnoresFuel(shooter)) {
            return MobCannonSupply.hasProjectile(cannon)
                    && CannonFireService.isAmmoAllowedFor(shooter, cannon.projectile());
        }
        return cannon.maxAffordablePowerLevel() >= CannonMount.MIN_POWER
                && CannonFireService.isAmmoAllowedFor(shooter, cannon.projectile());
    }

    public static boolean hasValidTargetInCannonRange(Mob mob, int minCannonRange) {
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive()) return false;

        return mob.distanceToSqr(target)
                > (double) minCannonRange * (double) minCannonRange;
    }
}