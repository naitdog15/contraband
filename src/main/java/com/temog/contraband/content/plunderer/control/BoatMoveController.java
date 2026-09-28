// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/entities/controllers/BoatMoveController.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.plunderer.control;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.plunderer.PlundererEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.phys.Vec3;

public class BoatMoveController extends MoveControl {

    // Sol review (2026-09-27, C2): vanilla Boat#controlBoat pushes forward at a flat 0.04 per tick regardless of
    // the rider's movement-speed attribute (Boat.java:630) - that is "player paddle power". This class instead
    // scaled by (speed / a fixed 0.1 baseline), but the Plunderer's own MOVEMENT_SPEED attribute base is 0.35, not
    // 0.1, so the old formula produced ~0.035 solo and ~0.14 two-crew (≈7/8 and ≈3.5x player speed) instead of the
    // intended quarter/full player speed. Normalizing by the mob's OWN base attribute below makes commandScale ≈ 1
    // at that mob's normal speed, so PLAYER_PADDLE_POWER * paddleScale is what actually reaches the boat.
    private static final float PLAYER_PADDLE_POWER = 0.04F;
    // arbitrary slow down so mobs dont outrun players - config: plunderer.solo_boat_speed
    // SB2 (LEAD-PLAN-shared-boat.md, owner ruling Q-SB): full player rowing speed for a two-Plunderer crew - vanilla
    // itself gives no extra speed for a 2nd passenger, but a solo mob paddler is deliberately slowed above.
    // config: plunderer.crew_boat_speed
    private static final float MAX_TURN_PER_TICK = 45;
    private static final float ONE_PADDLE_TURN_ANGLE = 60;

    public BoatMoveController(Mob mob) {
        super(mob);
    }

    @Override
    public void tick() {
        if (!(this.mob.getControlledVehicle() instanceof Boat boat)) {
            super.tick();
            return;
        }
        if (this.operation == Operation.MOVE_TO) {
            this.operation = Operation.WAIT;
            double dx = this.wantedX - boat.getX();
            double dz = this.wantedZ - boat.getZ();
            if (dx * dx + dz * dz < MIN_SPEED_SQR) {
                this.mob.setZza(0.0F);
                return;
            }
            float wantedYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
            float speed = (float) (this.speedModifier * this.mob.getAttributeValue(Attributes.MOVEMENT_SPEED));
            // PathNavigation stuck detection reads this
            this.mob.setSpeed(speed);
            this.mob.setZza(0.0F);
            driveBoat(boat, wantedYaw, speed);
        } else {
            // strafing and jumping mean nothing in a boat. Let it coast
            this.mob.setZza(0.0F);
        }
    }

    private void driveBoat(Boat boat, float wantedYaw, float speed) {
        float oldYaw = boat.getYRot();
        float newYaw = this.rotlerp(oldYaw, wantedYaw, MAX_TURN_PER_TICK);
        boat.setYRot(newYaw);
        // face the bow like a player would. Look control still turns the head
        this.mob.setYRot(newYaw);
        this.mob.setYBodyRot(newYaw);

        // C2: normalize by this mob's own base movement speed (not a fixed player-baseline constant) so a speed
        // modifier of 1 maps to commandScale 1, i.e. exactly PLAYER_PADDLE_POWER * paddleScale reaches the boat.
        double baseSpeed = this.mob.getAttributeBaseValue(Attributes.MOVEMENT_SPEED);
        float commandScale = baseSpeed > 0.0 ? Mth.clamp((float) (speed / baseSpeed), 0.0F, 1.0F) : 0.0F;
        float power = commandScale * PLAYER_PADDLE_POWER * paddleScale(boat);
        Vec3 push = new Vec3(
                Mth.sin(-newYaw * Mth.DEG_TO_RAD) * power,
                0.0,
                Mth.cos(newYaw * Mth.DEG_TO_RAD) * power);
        boat.setDeltaMovement(boat.getDeltaMovement().add(push));

        // same as Boat.controlBoat: both paddles when going forward, one when turning in place
        float turn = Mth.wrapDegrees(wantedYaw - oldYaw);
        boolean forward = Math.abs(turn) < ONE_PADDLE_TURN_ANGLE;
        boat.setPaddleState(forward || turn > 0, forward || turn < 0);
    }

    /** SB2: {@code plunderer.crew_boat_speed} when a second living Plunderer also rides {@code boat} (crewed),
     * else the ordinary slowed-down {@code plunderer.solo_boat_speed}. Read at use time, never cached. */
    private float paddleScale(Boat boat) {
        for (Entity passenger : boat.getPassengers()) {
            if (passenger != this.mob && passenger instanceof PlundererEntity crewmate && crewmate.isAlive()) {
                return ContrabandConfig.Plunderer.CREW_BOAT_SPEED.get().floatValue();
            }
        }
        return ContrabandConfig.Plunderer.SOLO_BOAT_SPEED.get().floatValue();
    }
}
