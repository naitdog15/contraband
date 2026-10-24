// New (plunderer v3, lord lane). A two-leg walk through the captain's quarters door: to the door, open it by hand (the gold door
// never opens for a mob's pathfinder), then on to the destination, optionally closing it behind him. Not a Goal: the hide,
// quarters, lure and bell goals each own one and call tick() every tick while they run.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.content.plunderer.PlundererEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

final class CaptainDoorWalk {
    enum Status { WALKING, ARRIVED, FAILED }

    private enum Leg { TO_DOOR, TO_DEST }

    private static final int REPATH_TICKS = 10;
    private static final int PROGRESS_CHECK = 20;
    private static final double PROGRESS_MIN = 0.5D;
    private static final int PROGRESS_FAIL_TICKS = 60;
    private static final int NULL_PATHS_FAIL = 3;

    private final PlundererEntity c;
    @Nullable private CaptainQuarters.Layout layout;
    @Nullable private BlockPos dest;
    private double speed = 1.0D;
    private boolean closeBehind;
    private boolean crossing;
    private boolean closedBehind;
    private Leg leg = Leg.TO_DEST;
    private int ticks;
    private int lastRepath;
    private int lastCheck;
    private int lastProgress;
    private double bestDist = Double.MAX_VALUE;
    private int nullPaths;

    CaptainDoorWalk(PlundererEntity c) {
        this.c = c;
    }

    void begin(@Nullable CaptainQuarters.Layout l, BlockPos dest, double speed, boolean closeBehind) {
        this.layout = l;
        this.dest = dest.immutable();
        this.speed = speed;
        this.closeBehind = closeBehind;
        this.crossing = l != null && l.contains(this.c) != l.contains(dest);
        this.closedBehind = false;
        this.ticks = 0;
        this.lastRepath = -REPATH_TICKS;
        this.nullPaths = 0;
        this.setLeg(this.crossing && this.doorShut() ? Leg.TO_DOOR : Leg.TO_DEST);
    }

    private void setLeg(Leg next) {
        this.leg = next;
        this.bestDist = Double.MAX_VALUE;
        this.lastCheck = this.ticks;
        this.lastProgress = this.ticks;
        this.nullPaths = 0;
        this.lastRepath = this.ticks - REPATH_TICKS;
        this.c.getNavigation().stop();
    }

    private boolean doorShut() {
        CaptainQuarters.Layout l = this.layout;
        return l != null && CaptainQuarters.isDoorClosed(this.c.level(), l);
    }

    Status tick() {
        BlockPos dest = this.dest;
        CaptainQuarters.Layout l = this.layout;
        if (dest == null || !(this.c.level() instanceof ServerLevel sl)) return Status.FAILED;
        this.ticks++;
        if (this.leg == Leg.TO_DOOR) {
            if (l == null || !this.doorShut()) {
                this.setLeg(Leg.TO_DEST);   // already open, or the door is gone
            } else {
                BlockPos near = l.contains(this.c) ? l.inside() : l.outside();
                double dx = this.c.getX() - (near.getX() + 0.5D), dz = this.c.getZ() - (near.getZ() + 0.5D);
                if (dx * dx + dz * dz <= 1.3D * 1.3D && Math.abs(this.c.getY() - near.getY()) <= 1.0D) {
                    this.c.getNavigation().stop();
                    this.c.getLookControl().setLookAt(Vec3.atCenterOf(l.door()));
                    this.c.swing(InteractionHand.MAIN_HAND);
                    CaptainQuarters.setDoor(sl, l, this.c, true);
                    this.setLeg(Leg.TO_DEST);
                } else {
                    return this.walkTo(near, Math.sqrt(dx * dx + dz * dz));
                }
            }
        }
        double dx = this.c.getX() - (dest.getX() + 0.5D), dz = this.c.getZ() - (dest.getZ() + 0.5D);
        double horiz = Math.sqrt(dx * dx + dz * dz);
        this.closeBehindIfDue(sl, l, dest);
        if (horiz <= 1.2D && Math.abs(this.c.getY() - dest.getY()) <= 1.0D) {
            this.c.getNavigation().stop();
            return Status.ARRIVED;
        }
        return this.walkTo(dest, horiz);
    }

    /** Close the door once, after the walk crossed it and he is clear of the frame; never on someone inside. */
    private void closeBehindIfDue(ServerLevel sl, @Nullable CaptainQuarters.Layout l, BlockPos dest) {
        if (!this.closeBehind || !this.crossing || this.closedBehind || l == null) return;
        if (l.contains(this.c) != l.contains(dest)) return;
        if (this.c.distanceToSqr(Vec3.atCenterOf(l.door())) < 4.0D) return;
        if (!CaptainQuarters.doorClear(sl, l) || CaptainQuarters.intruderInside(sl, this.c, l)) return;
        CaptainQuarters.setDoor(sl, l, this.c, false);
        this.closedBehind = true;
    }

    private Status walkTo(BlockPos target, double dist) {
        PathNavigation nav = this.c.getNavigation();
        if (nav.isDone() && this.ticks - this.lastRepath >= REPATH_TICKS) {
            this.lastRepath = this.ticks;
            Path p = nav.createPath(target, 0);
            if (p == null) {
                if (++this.nullPaths >= NULL_PATHS_FAIL) return Status.FAILED;
            } else {
                this.nullPaths = 0;
                nav.moveTo(p, this.speed);
            }
        }
        if (this.ticks - this.lastCheck >= PROGRESS_CHECK) {
            this.lastCheck = this.ticks;
            if (dist < this.bestDist - PROGRESS_MIN) {
                this.bestDist = dist;
                this.lastProgress = this.ticks;
            } else if (this.ticks - this.lastProgress >= PROGRESS_FAIL_TICKS) {
                return Status.FAILED;
            }
        }
        return Status.WALKING;
    }

    void stop() {
        this.c.getNavigation().stop();
        this.layout = null;
        this.dest = null;
    }
}
