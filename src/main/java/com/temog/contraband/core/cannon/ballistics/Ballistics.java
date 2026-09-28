// Ported from Supplementaries 3.9.9 common/block/cannon/CannonUtils.java (Supplementaries Team License 1.5;
// redistribution permitted by the owner, see README credits). Facade: 1.20.1 CannonBlockTile parameter replaced by
// plain values so this stays server-safe and tile-independent (B1/A2 also solve without a CannonBlockTile).
package com.temog.contraband.core.cannon.ballistics;

import net.mehvahdjukaar.supplementaries.common.block.blocks.CannonBlock;
import net.mehvahdjukaar.supplementaries.common.block.fire_behaviors.IBallisticBehavior;
import net.mehvahdjukaar.supplementaries.configs.CommonConfigs;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public final class Ballistics {
    private Ballistics() {}

    /** Upstream nudge so the shot lands in the block that was aimed at (H CannonUtils.java:30-31). */
    private static final float TARGET_NUDGE = 0.05f;

    /**
     * H CannonUtils.computeTrajectory with the tile replaced by plain values.
     *
     * @param origin      muzzle-independent solve origin (block cannon: pos.getCenter(); upstream getGlobalPosition(0))
     * @param firePower   firePower(powerLevel), NOT yet multiplied by data.initialSpeed()
     * @param minPitchDeg lower pitch bound, xRot convention (negative = up); +-360 = unbound
     */
    @Nullable
    public static BallisticTrajectory3D solve(Vec3 origin, Vec3 target, IBallisticBehavior.Data data, float firePower,
                                               ShootingMode mode, float minPitchDeg, float maxPitchDeg) {
        Vec3 local = target.subtract(origin);
        if (local.lengthSqr() < 1.0E-8) return null; // new guard: normalize() of zero is NaN
        local = local.add(local.normalize().scale(TARGET_NUDGE));
        float yaw = (float) Mth.atan2(-local.x, local.z);
        Vec2 point = new Vec2((float) Mth.length(local.x, local.z), (float) local.y);
        BallisticTrajectory t = BallisticTrajectory.findBest(point, data.gravity(), data.drag(),
                firePower * data.initialSpeed(), mode,
                minPitchDeg * Mth.DEG_TO_RAD, maxPitchDeg * Mth.DEG_TO_RAD);
        return t == null ? null : new BallisticTrajectory3D(t, yaw);
    }

    @Nullable
    public static BallisticTrajectory3D solve(Vec3 origin, Vec3 target, IBallisticBehavior.Data data, float firePower,
                                               ShootingMode mode) {
        return solve(origin, target, data, firePower, mode, -360f, 360f); // YawPitchRestraint.UNBOUND
    }

    /** H CannonUtils.point2dToVec3: (distance, height) at yaw -> world offset. */
    public static Vec3 point2dToVec3(Vec2 point, float yawRad) {
        return new Vec3(0, point.y, point.x).yRot(-yawRad);
    }

    /** Unit launch direction in world space for IFireItemBehavior.fire(..., direction, ...). */
    public static Vec3 launchDirection(BallisticTrajectory3D t) {
        return Vec3.directionFromRotation(t.trajectory().pitch() * Mth.RAD_TO_DEG, t.yaw() * Mth.RAD_TO_DEG);
    }

    /** 1.20.1 CannonBlockTile yaw (degrees) that fires along this solution (tile fires along -directionFromRotation). */
    public static float legacyTileYawDeg(BallisticTrajectory3D t) {
        return Mth.wrapDegrees(t.yaw() * Mth.RAD_TO_DEG + 180f);
    }

    /** 1.20.1 CannonBlockTile pitch (degrees, positive = up). */
    public static float legacyTilePitchDeg(BallisticTrajectory3D t) {
        return -t.trajectory().pitch() * Mth.RAD_TO_DEG;
    }

    /** Mirrors CannonBlockTile.getFirePower (A CannonBlockTile.java:221-223). Read at call time, never in a static init. */
    public static float firePower(int powerLevel) {
        return (float) Math.pow(powerLevel, CommonConfigs.Functional.CANNON_FIRE_POWER.get());
    }

    /**
     * Mirrors CannonBlockTile.computeTrajectoryData (A CannonBlockTile.java:143-155). Spawns a probe entity in
     * Supplementaries' fake level: call on the server and cache per ammo Item, as the tile does (trajectoryFor).
     * Not byte-identical to upstream's null-on-failure branch (B2s verification note 2): this returns
     * {@link IBallisticBehavior#LINE} instead of null, a strictly safer superset with no downstream NPE.
     */
    public static IBallisticBehavior.Data dataFor(ItemStack ammo, Level level) {
        if (ammo.isEmpty()) return IBallisticBehavior.LINE;
        var behavior = CannonBlock.getCannonBehavior(ammo.getItem());
        if (behavior instanceof IBallisticBehavior b) {
            IBallisticBehavior.Data d = b.calculateData(ammo, level);
            return d != null ? d : IBallisticBehavior.LINE;
        }
        return IBallisticBehavior.LINE;
    }
}
