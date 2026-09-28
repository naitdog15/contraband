// Ported from Supplementaries 3.1.43 client/cannon/CannonController.java:126-167 (crosshair ray) (Supplementaries
// Team License 1.5; redistribution permitted by the owner, see README credits), with the golden-section-search
// solve replaced by B2s's Ballistics.solve facade (HEAD-PLAN step 0: use the facade, don't re-derive the search;
// BallisticTrajectory.pitch() is already vanilla xRot convention, so no sign flip is needed at this call site).
// Replaces the 1.21 ClientPacketListenerMixin mount hint with a plain client-tick check (no mixin): vanilla sets
// mount.onboard inside the passenger packet handler, which runs before TickEvent.ClientTickEvent END of the same
// tick, so this END handler always sees the up-to-date vehicle. B1 translation spec s3.9.
package com.temog.contraband.client.cannonboat;

import com.temog.contraband.content.cannonboat.CannonBoatEntity;
import com.temog.contraband.content.cannonboat.ServerBoundCannonBoatControlPacket;
import com.temog.contraband.core.cannon.ballistics.BallisticTrajectory3D;
import com.temog.contraband.core.cannon.ballistics.Ballistics;
import com.temog.contraband.core.cannon.ballistics.ShootingMode;
import com.temog.contraband.network.ContrabandNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import org.jetbrains.annotations.Nullable;

public final class CannonBoatClientControl {
    private CannonBoatClientControl() {}

    private static boolean wasSprintDown;
    private static int sequence;
    private static float sentYaw = Float.NaN, sentPitch = Float.NaN;
    @Nullable private static Entity lastVehicle;
    /** Read by CannonBoatHud for the crosshair hit/miss tint. */
    @Nullable public static BallisticTrajectory3D lastSolution;

    public static void onClientTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) {
            lastVehicle = null;
            lastSolution = null;
            wasSprintDown = false;
            return;
        }
        boolean sprint = mc.options.keySprint.isDown();
        Entity v = p.getVehicle();
        if (v instanceof CannonBoatEntity boat && boat.getControllingPassenger() == p) {
            if (v != lastVehicle) {
                sequence = 0;
                sentYaw = sentPitch = Float.NaN;
                mc.gui.setOverlayMessage(Component.translatable("message.supplementaries.cannon_maneuver",
                        mc.options.keyShift.getTranslatedKeyMessage(), mc.options.keySprint.getTranslatedKeyMessage()), false);
            }
            tickDriver(mc, p, boat, sprint && !wasSprintDown && mc.screen == null);
        } else if (lastVehicle instanceof CannonBoatEntity old) {
            old.clearClientPredictedAim();
            lastSolution = null;
        }
        lastVehicle = v;
        wasSprintDown = sprint;
    }

    private static void tickDriver(Minecraft mc, LocalPlayer p, CannonBoatEntity boat, boolean firePressed) {
        byte flags = 0;
        float sendYaw = boat.getAimYawLocal(1f), sendPitch = boat.getAimPitch(1f);
        if (!boat.isFiring()) {                                            // aim frozen during the fuse
            float[] aim = computeAim(p, boat);                             // {localYaw, pitch}
            boat.setClientPredictedAim(aim[0], aim[1]);
            sendYaw = aim[0];
            sendPitch = aim[1];
            if (Float.isNaN(sentYaw) || Math.abs(Mth.wrapDegrees(aim[0] - sentYaw)) > 0.5f
                    || Math.abs(aim[1] - sentPitch) > 0.5f) {
                flags |= ServerBoundCannonBoatControlPacket.AIM;
                sentYaw = aim[0];
                sentPitch = aim[1];
            }
        }
        if (firePressed && boat.readyToFire()) {
            flags |= ServerBoundCannonBoatControlPacket.FIRE | ServerBoundCannonBoatControlPacket.AIM;
        }
        if (flags != 0) {
            ContrabandNetwork.CHANNEL.sendToServer(new ServerBoundCannonBoatControlPacket(boat.getId(),
                    sendYaw, sendPitch, boat.getPowerLevel(), flags, ++sequence));
        }
    }

    /** A/client/cannon/CannonController.java:126-153; the solve step now goes through B2s's facade. */
    static float[] computeAim(LocalPlayer p, CannonBoatEntity boat) {
        Vec3 eye = p.getEyePosition(1f);
        Vec3 end = eye.add(p.getViewVector(1f).scale(128));
        HitResult hit = p.level().clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, p));

        lastSolution = Ballistics.solve(boat.cannonPosition(1f), hit.getLocation(), boat.ballisticData(),
                boat.firePower(), ShootingMode.DOWN);

        float worldYaw, pitch;
        if (lastSolution != null) {
            worldYaw = lastSolution.yaw() * Mth.RAD_TO_DEG;
            pitch = lastSolution.trajectory().pitch() * Mth.RAD_TO_DEG;
        } else {
            worldYaw = p.getYRot();
            pitch = p.getXRot();
        }
        return new float[]{Mth.wrapDegrees(worldYaw - boat.getYRot()), Mth.clamp(pitch, -90f, 90f)};
    }

    /** From CannonBoatScreen.onClose. */
    public static void sendPower(CannonBoatEntity boat, byte power) {
        ContrabandNetwork.CHANNEL.sendToServer(new ServerBoundCannonBoatControlPacket(boat.getId(), 0, 0, power,
                ServerBoundCannonBoatControlPacket.POWER, ++sequence));
    }
}
