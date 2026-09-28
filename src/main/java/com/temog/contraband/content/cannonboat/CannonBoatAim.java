// Ported from Supplementaries 3.9.9 common/block/cannon/BoatReferenceFrame.java, EntityReferenceFrame.java
// (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
// B1 translation spec s3.2. Server-safe maths only: no client imports, no CannonBoatEntity dependency (usable by
// both the entity and the renderer without a compile-order cycle).
package com.temog.contraband.content.cannonboat;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Angle conventions (B1 translation spec s3 header):
 * <ul>
 *   <li><b>Entity convention</b> (degrees): yaw 0 = +Z, increasing clockwise from above; pitch positive = down.
 *       {@code Vec3.directionFromRotation(pitch, yaw)}.</li>
 *   <li><b>Block-cannon ("tile") convention</b>, used by Supplementaries' renderer/particle/FX code:
 *       {@code tileYaw = worldYaw + 180}, {@code tilePitch = -pitch}.</li>
 * </ul>
 */
public final class CannonBoatAim {
    private CannonBoatAim() {}

    /**
     * Port of {@code BoatReferenceFrame.position(pt)}: the boat's position plus {@code offset} rotated by the
     * boat's current view yaw (matches the render pose's {@code YP(180 - boatYaw)} + translate).
     *
     * @param boat   the riding entity (a {@code Boat}; kept as {@code Entity} to avoid a package dependency cycle)
     * @param offset local offset from the boat's position (e.g. {@code CannonBoatEntity.getCannonOffset()})
     */
    public static Vec3 cannonCenter(Entity boat, Vec3 offset, float pt) {
        return boat.getPosition(pt).add(offset.yRot(-(boat.getViewYRot(pt) + 180f) * Mth.DEG_TO_RAD));
    }

    /** World-space unit direction for a (yaw, pitch) pair in entity convention. */
    public static Vec3 facing(float worldYawDeg, float pitchDeg) {
        return Vec3.directionFromRotation(pitchDeg, worldYawDeg);
    }

    /** Entity-convention yaw/local yaw -> block-cannon ("tile") yaw, degrees. */
    public static float tileYaw(float worldOrLocalYawDeg) {
        return worldOrLocalYawDeg + 180f;
    }

    /** Entity-convention pitch -> block-cannon ("tile") pitch, degrees. */
    public static float tilePitch(float pitchDeg) {
        return -pitchDeg;
    }

    /** World yaw (entity convention, degrees) that points from {@code from} to {@code to}. */
    public static float worldYawTo(Vec3 from, Vec3 to) {
        Vec3 v = to.subtract(from);
        return (float) (Mth.atan2(-v.x, v.z) * Mth.RAD_TO_DEG);
    }
}
