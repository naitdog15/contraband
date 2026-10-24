// New (plunderer v3, lord lane). The Plunderlord's answer to water: he summons a plain boat when he touches it (or reuses one),
// sits a beat, then casts a teleport back onto his ship, dismounting cleanly first. He never uses the crew boat AI. The summoned
// boat is removed when he leaves it (it does not spend his reserve boat, and it is not a cannon boat).
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.PlundererVariant;
import com.temog.contraband.content.plunderer.weapon.ShadowStep;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;

public class CaptainWaterEscapeGoal extends Goal {
    private static final int WATER_TICKS = 4;
    private static final int UNDERWATER_CAP = 40;
    private static final int RIDE_BEAT = 12;
    private static final int CAST_TICKS = 12;
    private static final int SUMMON_COOLDOWN = 200;
    private static final double REUSE_RADIUS = 3.0D;
    private static final double MAX_RETURN_DIST = 48.0D;
    private static final int RETRY_DELAY = 60;
    private static final int CLEAR_LOCKOUT = 40;

    private enum Phase { RIDE, CAST, DISMOUNT, BLINK }

    private final PlundererEntity captain;
    private Phase phase = Phase.RIDE;
    private int phaseTick;
    @Nullable private Vec3 dest;
    @Nullable private Boat summoned;
    private boolean wasInBoat;
    private long summonReadyAt;
    private long retryAt;
    private boolean done;

    public CaptainWaterEscapeGoal(PlundererEntity captain) {
        this.captain = captain;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public boolean canUse() {
        PlundererEntity c = this.captain;
        if (c.getVariant() != PlundererVariant.CAPTAIN || c.isDecoy() || !c.isAlive()) return false;
        if (c.level().getGameTime() < this.retryAt) return false;
        // Any boat, however he got in; or standing in water for a few ticks.
        if (c.getVehicle() instanceof Boat) return true;
        if (c.isPassenger() || !c.isInWater() || c.getInWaterTicks() < WATER_TICKS) return false;
        // Wait until the boat spot search can succeed (it scans his feet layer and needs air above it; FloatGoal
        // lifts him there), but do not wait forever: a flooded hold never gets there and falls through to the cast.
        return c.level().getBlockState(c.blockPosition().above()).isAir() || c.getInWaterTicks() >= UNDERWATER_CAP;
    }

    @Override
    public boolean canContinueToUse() {
        return !this.done && this.captain.isAlive();
    }

    @Override
    public void start() {
        PlundererEntity c = this.captain;
        this.done = false;
        this.phaseTick = 0;
        this.dest = null;
        this.phase = Phase.RIDE;
        // A boat summoned on an earlier attempt stays "summoned" only if he is seated in it or re-boards it below.
        Boat prev = this.summoned;
        this.summoned = null;
        this.wasInBoat = false;
        c.getNavigation().stop();
        if (c.getVehicle() instanceof Boat vehicle) {
            if (vehicle == prev && vehicle.isAlive()) this.summoned = vehicle;
            this.releaseSummoned(prev);
            this.wasInBoat = true;
            return;   // already seated: sit a beat, then teleport
        }
        if (!(c.level() instanceof ServerLevel sl) || !ContrabandConfig.Plunderer.USE_BOATS.get() || this.enclosed(sl)) {
            this.releaseSummoned(prev);
            this.phase = Phase.CAST;   // boats off, or flooded hold / water under a deck: teleport out of the water
            return;
        }
        // Reuse an empty boat beside him.
        Boat reuse = null;
        for (Boat b : sl.getEntitiesOfClass(Boat.class, c.getBoundingBox().inflate(REUSE_RADIUS), e -> e.isAlive() && e.getPassengers().isEmpty())) {
            reuse = b;
            break;
        }
        if (reuse != null && c.startRiding(reuse) && c.isPassenger()) {
            if (reuse == prev) this.summoned = reuse;   // his own earlier boat: still his to discard
            this.releaseSummoned(prev);
            this.wasInBoat = true;
            return;
        }
        this.releaseSummoned(prev);
        // Summon a plain boat (his own spell: the reserve boat is not spent, and it is never a cannon boat).
        if (sl.getGameTime() >= this.summonReadyAt) {
            BlockPos spot = SummonBoatGoal.findPlacementSpotFor(c);
            if (spot != null) {
                Boat.Type wood = c.getReserveBoatWood() != null ? c.getReserveBoatWood() : Boat.Type.OAK;
                SummonBoatGoal.Deploy d = SummonBoatGoal.deployBoat(c, spot, wood, false);
                if (d.mounted()) {
                    this.summoned = d.placed();
                    this.summonReadyAt = sl.getGameTime() + SUMMON_COOLDOWN;
                    this.wasInBoat = true;
                    return;
                }
                if (d.placed() != null) d.placed().discard();   // placed but he is not seated: leave no boat behind
            }
        }
        this.phase = Phase.CAST;   // nothing worked: teleport out of the water
    }

    /** A roof within reach above his head (a flooded hold, water under a deck): no room for a boat. Not the hull box, which also covers open water beside the hull. */
    private boolean enclosed(ServerLevel sl) {
        BlockPos base = this.captain.blockPosition();
        for (int dy = 2; dy <= 5; dy++) {
            BlockPos p = base.above(dy);
            if (!sl.getBlockState(p).getCollisionShape(sl, p).isEmpty()) return true;
        }
        return false;
    }

    @Override
    public void tick() {
        if (this.done || !(this.captain.level() instanceof ServerLevel sl)) return;
        switch (this.phase) {
            case RIDE -> this.tickRide();
            case CAST -> this.tickCast(sl);
            case DISMOUNT -> this.phase = Phase.BLINK;   // one idle tick: the boat's passenger packet goes out before his position packet
            case BLINK -> this.tickBlink(sl);
        }
    }

    private void tickRide() {
        PlundererEntity c = this.captain;
        c.getNavigation().stop();
        BlockPos home = c.getShipHomePos();
        if (home != null) c.getLookControl().setLookAt(home.getX() + 0.5D, c.getEyeY(), home.getZ() + 0.5D);
        if (++this.phaseTick >= RIDE_BEAT) {
            this.phase = Phase.CAST;
            this.phaseTick = 0;
        }
    }

    private void tickCast(ServerLevel sl) {
        PlundererEntity c = this.captain;
        if (this.phaseTick == 0) {
            this.dest = this.pickReturnStand(sl);
            if (this.dest == null) {
                this.giveUpForNow(sl);
                return;
            }
            c.setAction(PlundererEntity.ACTION_CAST_STEP);
            c.setCastTicksLeft(CAST_TICKS + 10);
            c.playSound(SoundEvents.EVOKER_PREPARE_ATTACK, 1.0F, 0.9F);
        }
        Vec3 dest = this.dest;
        if (dest != null) c.getLookControl().setLookAt(dest.x, c.getEyeY(), dest.z);
        if (++this.phaseTick < CAST_TICKS) return;
        // Revalidate the stand after the telegraph, or pick again.
        StructureStart ship = c.getBoardingShip();
        if (dest == null || (ship != null && !CaptainShipBounds.isValidStand(c, dest, ship))) {
            this.dest = dest = this.pickReturnStand(sl);
            if (dest == null) {
                this.giveUpForNow(sl);
                return;
            }
        }
        if (c.isPassenger()) {
            c.stopRiding();
            if (c.isPassenger()) {   // an EntityMountEvent handler refused the dismount: try again later
                this.giveUpForNow(sl);
                return;
            }
            // Confirmed unmounted: land navigation and move control back, boat trips and rescue flags cleared.
            c.clearBoatTripState(CLEAR_LOCKOUT);
            this.phase = Phase.DISMOUNT;
            return;
        }
        // Not a passenger (no boat was used, or AbandonShipGoal dismounted him first).
        if (this.summoned != null || this.wasInBoat) c.clearBoatTripState(CLEAR_LOCKOUT);
        this.phase = Phase.BLINK;
        this.tickBlink(sl);
    }

    private void tickBlink(ServerLevel sl) {
        PlundererEntity c = this.captain;
        Vec3 dest = this.dest;
        if (dest == null || c.isPassenger() || c.isVehicle()) {   // something put him back on a boat: start over later
            this.giveUpForNow(sl);
            return;
        }
        ShadowStep.blink(sl, c, dest, false, true);
        if (c.distanceToSqr(dest) > 4.0D) {   // blink refused: do not report success
            this.giveUpForNow(sl);
            return;
        }
        c.setAction(PlundererEntity.ACTION_NONE);
        Boat boat = this.summoned;
        if (boat != null && boat.isAlive() && boat.getPassengers().isEmpty()) boat.discard();   // the origin burst masks it
        this.summoned = null;
        this.done = true;
    }

    private void giveUpForNow(ServerLevel sl) {
        this.retryAt = sl.getGameTime() + RETRY_DELAY;
        this.done = true;
        this.releaseSummoned(this.summoned);   // an empty boat he is not seated in is litter; one he still rides is kept for the retry
    }

    /** Discards a boat he summoned once nobody is in it and he is not riding it; clears the field if it held that boat. */
    private void releaseSummoned(@Nullable Boat boat) {
        if (boat == null || boat == this.captain.getVehicle()) return;
        if (boat.isAlive() && boat.getPassengers().isEmpty()) boat.discard();
        if (boat == this.summoned) this.summoned = null;
    }

    /** A dry deck stand on his ship (the quarters when calm, the open deck when fighting), within reach; null when none. */
    @Nullable
    private Vec3 pickReturnStand(ServerLevel sl) {
        PlundererEntity c = this.captain;
        StructureStart ship = c.getBoardingShip();
        if (ship == null) {
            // Homeless fallback: a dry stand within 10 blocks.
            for (int i = 0; i < 24; i++) {
                double x = c.getX() + c.getRandom().nextInt(21) - 10;
                double z = c.getZ() + c.getRandom().nextInt(21) - 10;
                Vec3 s = ShadowStep.findStand(sl, c, x, c.getY() + 1.0D, z);
                if (s != null && sl.getFluidState(BlockPos.containing(s)).isEmpty() && sl.getFluidState(BlockPos.containing(s).below()).isEmpty()) return s;
            }
            return null;
        }
        CaptainQuarters.Layout l = CaptainQuarters.of(sl, ship, c);
        if (!c.isCaptainEngaged() && l != null) {
            List<BlockPos> cells = new ArrayList<>(l.cellList());
            Collections.shuffle(cells, new java.util.Random(c.getRandom().nextLong()));
            for (int i = 0; i < Math.min(12, cells.size()); i++) {
                BlockPos cell = cells.get(i);
                Vec3 s = CaptainShipBounds.findShipStand(c, cell.getX() + 0.5D, cell.getY(), cell.getZ() + 0.5D, ship);
                if (s != null && l.contains(BlockPos.containing(s)) && this.inReach(s)) return s;
            }
        } else if (c.isCaptainEngaged()) {
            Vec3 s = CaptainQuarters.standOffSpot(c, l, ship);
            if (s != null && this.inReach(s)) return s;
        }
        Vec3 open = CaptainQuarters.anyOpenDeckStand(c, ship);
        if (open != null && this.inReach(open)) return open;
        // Last resort: hull samples, the nearest valid stand.
        List<net.minecraft.world.level.levelgen.structure.BoundingBox> hull = CaptainShipBounds.hullBoxes(ship);
        if (hull.isEmpty()) return null;
        int top = CaptainShipBounds.hullTopY(ship);
        Vec3 best = null;
        double bestSq = Double.MAX_VALUE;
        for (int i = 0; i < 24; i++) {
            var b = hull.get(c.getRandom().nextInt(hull.size()));
            double x = b.minX() + c.getRandom().nextInt(b.getXSpan()) + 0.5D;
            double z = b.minZ() + c.getRandom().nextInt(b.getZSpan()) + 0.5D;
            int yHint = b.minY() + 1 + c.getRandom().nextInt(Math.max(1, Math.min(b.maxY(), top) - b.minY()));
            Vec3 s = CaptainShipBounds.findShipStand(c, x, yHint, z, ship);
            if (s == null || !this.inReach(s)) continue;
            double d = c.distanceToSqr(s);
            if (d < bestSq) {
                bestSq = d;
                best = s;
            }
        }
        return best;
    }

    private boolean inReach(Vec3 s) {
        return this.captain.distanceToSqr(s) <= MAX_RETURN_DIST * MAX_RETURN_DIST;
    }

    @Override
    public void stop() {
        PlundererEntity c = this.captain;
        if (c.getAction() == PlundererEntity.ACTION_CAST_STEP) c.setAction(PlundererEntity.ACTION_NONE);
        this.phase = Phase.RIDE;
        this.phaseTick = 0;
        this.dest = null;
    }
}
