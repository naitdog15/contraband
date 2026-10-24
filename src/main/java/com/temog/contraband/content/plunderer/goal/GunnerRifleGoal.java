// New (Gunner flintlock rifle, no upstream equivalent). Ranged attack for the GUNNER variant: a telegraphed hitscan
// (aim with a muzzle glint, lock click, fire; sometimes a choke) followed by a long reload during which the gunner
// keeps its distance instead of charging in. Shot maths, muzzle effects and sound cues are shared with the player's rifle via RifleBallistics.
// Same fixed-role split as SeatedMeleeGoal (flags set once in the constructor, see its class doc): onFoot runs only
// off a vehicle, seated only for a non-driving boat passenger, so a gunner at the wheel keeps UseCannonBoatGoal /
// BoatRestockGoal. Both own MOVE+LOOK and set PlundererEntity#rifleTaskActive: the whole aim/load/fire is ONE
// exclusive task (no pathing, no other goal) that only a cancel ends; repositioning happens after it, not during. Vanilla timing facts (GoalSelector polls canUse every 2nd tick, tick() runs
// every tick only with requiresUpdateEveryTick) mean every timer here counts in tick() or compares game time.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.PlundererVariant;
import com.temog.contraband.content.plunderer.goal.PlundererZones.PlundererZone;
import com.temog.contraband.content.plunderer.weapon.PlundererWeaponRegistry;
import com.temog.contraband.content.plunderer.weapon.RifleBallistics;
import com.temog.contraband.content.plunderer.weapon.ShadowStep;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;

public class GunnerRifleGoal extends Goal {
    private static final double SHOT_RANGE = 28.0;
    private static final int LOCK_LEAD = 6;          // ticks before FIRE that the aim point locks
    private static final int VOLLEY_CAP = 2;         // other gunners already aiming at the same target
    private static final double RETREAT_BELOW = 8.0;
    private static final double APPROACH_ABOVE = 16.0;
    private static final double FACING_DEG = 12.0;   // max horizontal angle between facing and target to scope/fire
    private static final int FACING_GRACE = 20;      // extra aim ticks allowed to finish turning before the shot is aborted

    private enum Phase { AIM, RELOAD }

    private final PlundererEntity mob;
    // Fixed for this instance's lifetime (never recomputed in canUse), see the class comment.
    private final boolean seated;

    private Phase phase = Phase.AIM;
    private int phaseTick;
    private int aimLength;
    private int reloadLength;
    private int noLosTicks;
    private int closeTicks;
    private int graceTicks;
    private long nextShotTick;
    private long yieldUntil;
    private long nextVolleyEval;
    private long zoneMismatchSince = -1L;
    private boolean volleyOk = true;
    private boolean finished;
    private boolean repositionOnStop;
    @Nullable
    private LivingEntity startTarget;
    @Nullable
    private PlundererZone startZone;
    @Nullable
    private PlundererZone startTargetZone;
    @Nullable
    private Vec3 aimPoint;

    private GunnerRifleGoal(PlundererEntity mob, boolean seated) {
        this.mob = mob;
        this.seated = seated;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    /** Runs only while the gunner is not riding anything. */
    public static GunnerRifleGoal onFoot(PlundererEntity mob) {
        return new GunnerRifleGoal(mob, false);
    }

    /** Runs only while the gunner is a non-controlling boat passenger (MOVE+LOOK, never steers). */
    public static GunnerRifleGoal seated(PlundererEntity mob) {
        return new GunnerRifleGoal(mob, true);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public boolean canUse() {
        if (!this.baseValid()) return false;
        long now = this.mob.level().getGameTime();
        if (now < this.yieldUntil || now < this.nextShotTick) return false;
        LivingEntity target = this.mob.getTarget();
        if (!this.targetValid(target) || !this.mob.hasLineOfSight(target)) return false;
        // Volley cap, polled at most every 10 ticks (the result is cached in between).
        if (now >= this.nextVolleyEval) {
            this.nextVolleyEval = now + 10;
            this.volleyOk = this.aimingAtSameTarget(target) < VOLLEY_CAP;
        }
        return this.volleyOk;
    }

    @Override
    public boolean canContinueToUse() {
        if (this.finished || !this.baseValid() || this.mob.level().getGameTime() < this.yieldUntil) return false;
        return this.targetValid(this.mob.getTarget());
    }

    /** Config, variant, rifle in hand and this instance's fixed seat role. */
    private boolean baseValid() {
        PlundererEntity m = this.mob;
        if (m.getVariant() != PlundererVariant.GUNNER || !ContrabandConfig.Plunderer.GUNNER_RIFLE.get()) return false;
        if (!m.isAlive() || !m.getMainHandItem().is(PlundererWeaponRegistry.FLINTLOCK_RIFLE.get())) return false;
        return this.seated ? m.isPassenger() && m.getControlledVehicle() == null : !m.isPassenger();
    }

    private boolean targetValid(@Nullable LivingEntity target) {
        return target != null && target.isAlive() && !CombatRangePolicy.isAllied(this.mob, target)
                && !CombatRangePolicy.isCoPassenger(this.mob, target)
                && CombatRangePolicy.rifleEligible(this.mob, target);
    }

    private int aimingAtSameTarget(LivingEntity target) {
        List<PlundererEntity> near = this.mob.level().getEntitiesOfClass(PlundererEntity.class,
                this.mob.getBoundingBox().inflate(32.0),
                e -> e != this.mob && e.isAlive() && e.getAction() == PlundererEntity.ACTION_AIM_RIFLE && e.getTarget() == target);
        return near.size();
    }

    @Override
    public void start() {
        this.closeTicks = 0;
        this.zoneMismatchSince = -1L;
        this.finished = false;
        this.repositionOnStop = false;
        this.mob.setRifleTaskActive(true);
        this.startTarget = this.mob.getTarget();
        this.startZone = this.mob.getZone();
        this.startTargetZone = this.startTarget == null ? null : this.mob.getTargetZone(this.startTarget);
        this.mob.setAggressive(true);
        this.mob.getNavigation().stop();
        // The desync extra applies to the first AIM only, so a squad's volleys do not land on the same tick.
        this.beginAim(this.mob.getRandom().nextInt(11));
    }

    private void beginAim(int extra) {
        this.phase = Phase.AIM;
        this.phaseTick = 0;
        this.noLosTicks = 0;
        this.graceTicks = 0;
        this.aimPoint = null;
        this.mob.getNavigation().stop();
        this.aimLength =(this.mob.level().getDifficulty() == Difficulty.HARD ? 20 : 24) + extra;
        // Scope pose only once facing the target (a swimmer or boat passenger may still be turning).
        if (this.isFacing(this.mob.getTarget())) this.mob.setAction(PlundererEntity.ACTION_AIM_RIFLE);
        RifleBallistics.cue(this.mob.level(), this.mob, RifleBallistics.Cue.COCK);
    }

    @Override
    public void stop() {
        this.mob.setRifleTaskActive(false);
        if (this.repositionOnStop && this.mob.level() instanceof ServerLevel sl && this.mob.getTarget() != null
                && !this.mob.isPassenger() && !this.mob.isInWater()) {
            this.repositionOnStop = false;
            this.reposition(sl, this.mob.getTarget(), Math.sqrt(this.mob.distanceToSqr(this.mob.getTarget())));
        }
        // An aim that never fired (target lost, LOS gone, pushed off) must not be re-entered instantly.
        if (this.phase == Phase.AIM) this.nextShotTick = this.mob.level().getGameTime() + 20;
        this.aimPoint = null;
        this.mob.setAggressive(false);
        if (this.mob.getAction() == PlundererEntity.ACTION_AIM_RIFLE) this.mob.setAction(PlundererEntity.ACTION_NONE);
    }

    @Override
    public void tick() {
        LivingEntity target = this.mob.getTarget();
        if (target == null || !(this.mob.level() instanceof ServerLevel level)) return;
        // Cancel: target changed, or the gunner / its target changed zone (seeking land or sea).
        boolean mismatch = this.mob.getZone() != this.startZone
                || this.mob.getTargetZone(target) != this.startTargetZone;
        if (!mismatch) this.zoneMismatchSince = -1L;
        else if (this.zoneMismatchSince < 0L) this.zoneMismatchSince = level.getGameTime();
        if (target != this.startTarget || (mismatch && level.getGameTime() - this.zoneMismatchSince >= 10)) {
            this.cancel(level);
            return;
        }
        this.mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
        this.forceFacing(target);
        double distSqr = this.mob.distanceToSqr(target);

        // Melee fallback: cornered (the retreat is not working) for 1.5 s hands over to the rifle-butt melee goal.
        this.closeTicks = distSqr < 3.5 * 3.5 ? this.closeTicks + 1 : Math.max(0, this.closeTicks - 1);
        if (this.closeTicks >= 30) {
            this.yieldUntil = level.getGameTime() + 60;
            this.closeTicks = 0;
            this.finished = true;
            return;   // canContinueToUse now fails on the yield
        }

        this.phaseTick++;
        if (this.phase == Phase.AIM) this.tickAim(level, target);
        else this.tickReload(level, target, Math.sqrt(distSqr));
    }

    private void tickAim(ServerLevel level, LivingEntity target) {
        this.noLosTicks = this.mob.hasLineOfSight(target) ? 0 : this.noLosTicks + 1;
        if (this.noLosTicks > 10) {
            this.cancel(level);   // lost sight mid-aim: no shot, task ends
            return;
        }
        boolean facing = this.isFacing(target);
        boolean scoped = this.mob.getAction() == PlundererEntity.ACTION_AIM_RIFLE;
        if (facing && !scoped) this.mob.setAction(PlundererEntity.ACTION_AIM_RIFLE);
        else if (!facing && scoped) this.mob.setAction(PlundererEntity.ACTION_NONE);
        if (!facing && this.phaseTick >= this.aimLength) {
            // Still turning at the end of the aim: stretch it a little, then give up without firing.
            if (this.graceTicks++ >= FACING_GRACE) this.cancel(level);
            return;
        }
        Vec3 dir = this.mob.getLookAngle();
        int remaining = this.aimLength - this.phaseTick;
        if (this.phaseTick == 1 || remaining == LOCK_LEAD) {   // two glints per aim: when it starts and at the lock (was a 2-crit spray every 4 ticks)
            Vec3 m = RifleBallistics.muzzlePos(this.mob, dir);
            level.sendParticles(ParticleTypes.CRIT, m.x, m.y, m.z, 1, 0.02, 0.02, 0.02, 0.0);
        }
        if (remaining == LOCK_LEAD) {
            this.aimPoint = target.getEyePosition().subtract(0.0, 0.25, 0.0);   // torso
            RifleBallistics.cue(level, this.mob, RifleBallistics.Cue.LOCK);
        }
        if (this.phaseTick >= this.aimLength) this.fire(level);
    }

    private void fire(ServerLevel level) {
        if (!this.isFacing(this.mob.getTarget())) {   // never shoot sideways; tickAim normally catches this first
            this.cancel(level);
            return;
        }
        int reload = switch (level.getDifficulty()) {
            case EASY -> 100;
            case HARD -> 60;
            default -> 80;
        };
        this.mob.setAction(PlundererEntity.ACTION_NONE);
        this.nextShotTick = level.getGameTime() + reload;   // canUse enforces the reload even if the goal stops mid-reload
        if (this.mob.getRandom().nextFloat() < ContrabandConfig.PlundererRifle.CHOKE_CHANCE.get()) {
            // same misfire as the player's rifle: no shot, the ball rolls out, back to reloading
            RifleBallistics.choke(level, this.mob);
            RifleBallistics.dropBall(level, this.mob, new ItemStack(Items.IRON_NUGGET));
            this.startReload(reload);
            return;
        }
        Vec3 aim = this.aimPoint != null ? this.aimPoint : this.mob.getTarget().getEyePosition().subtract(0.0, 0.25, 0.0);
        float damage = switch (level.getDifficulty()) {
            case EASY -> 4.0F;
            case HARD -> 8.0F;
            default -> 6.0F;
        };
        // Runs on to SHOT_RANGE past the aim point, so only a sidestep or cover after the lock dodges it.
        RifleBallistics.fireAndTrace(level, this.mob, this.mob.getEyePosition(), aim, damage, SHOT_RANGE, false);
        this.mob.swing(InteractionHand.MAIN_HAND);
        this.startReload(reload);
    }

    /** True when the horizontal angle between the mob's facing and the direction to the target is within FACING_DEG. */
    private boolean isFacing(@Nullable LivingEntity target) {
        if (target == null) return false;
        Vec3 look = this.mob.getLookAngle();
        double dx = target.getX() - this.mob.getX();
        double dz = target.getZ() - this.mob.getZ();
        double lookLen = Math.sqrt(look.x * look.x + look.z * look.z);
        double toLen = Math.sqrt(dx * dx + dz * dz);
        if (lookLen < 1.0E-4 || toLen < 1.0E-4) return true;   // straight up/down or on top of it: nothing to turn toward
        double cos = (look.x * dx + look.z * dz) / (lookLen * toLen);
        return Math.toDegrees(Math.acos(Mth.clamp(cos, -1.0, 1.0))) <= FACING_DEG;
    }

    /** Swimming or seated mobs have their look overwritten by movement/body rotation, so steer yaw directly (30 deg/tick). */
    private void forceFacing(LivingEntity target) {
        if (!this.seated && !this.mob.isInWater()) return;
        double dx = target.getX() - this.mob.getX();
        double dz = target.getZ() - this.mob.getZ();
        if (dx * dx + dz * dz < 1.0E-4) return;
        float want = (float) (Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
        float yaw = Mth.approachDegrees(this.mob.getYRot(), want, 30.0F);
        this.mob.setYRot(yaw);
        this.mob.yBodyRot = Mth.approachDegrees(this.mob.yBodyRot, want, 30.0F);
        this.mob.setYHeadRot(Mth.approachDegrees(this.mob.getYHeadRot(), want, 30.0F));
    }

    /** Ends the task (no shot); other goals, including repositioning, may run after the ~20 tick lockout. */
    private void cancel(ServerLevel level) {
        this.yieldUntil = level.getGameTime() + 20;
        this.nextShotTick = Math.max(this.nextShotTick, level.getGameTime() + 20);
        this.finished = true;
    }

    private void startReload(int ticks) {
        this.phase = Phase.RELOAD;
        this.phaseTick = 0;
        this.reloadLength = ticks;
        this.aimPoint = null;
        this.mob.setAction(PlundererEntity.ACTION_NONE);
    }

    private void tickReload(ServerLevel level, LivingEntity target, double dist) {
        if (this.phaseTick == 20) {
            RifleBallistics.cue(level, this.mob, RifleBallistics.Cue.LOAD_START);
        } else if (this.phaseTick == 50) {
            RifleBallistics.cue(level, this.mob, RifleBallistics.Cue.LOAD_MIDDLE);
        }
        if (this.phaseTick >= this.reloadLength) {
            boolean band = dist >= RETREAT_BELOW && dist <= APPROACH_ABOVE;
            boolean canMove = !this.seated && !this.mob.isInWater();   // a swimmer must not paddle away; it only keeps facing
            if (!this.mob.hasLineOfSight(target)) {
                this.finished = true;   // no shot line: end, melee/pathing re-establishes LOS and canUse re-arms
            } else if (canMove && !band) {
                this.yieldUntil = level.getGameTime() + 20;
                this.repositionOnStop = true;   // band wrong: end the task, then step to a better spot in normal state
                this.finished = true;
            } else {
                this.beginAim(0);
            }
        }
    }

    /** One step toward the 8-16 block band, run after the rifle task ends. Every destination goes through ShadowStep.findStand (dry floor). */
    private void reposition(ServerLevel level, LivingEntity target, double dist) {
        Vec3 me = this.mob.position();
        Vec3 away = new Vec3(me.x - target.getX(), 0.0, me.z - target.getZ());
        if (away.lengthSqr() < 1.0E-4) return;
        away = away.normalize();
        Vec3 side = new Vec3(-away.z, 0.0, away.x);
        double speed = dist < RETREAT_BELOW ? 1.15 : dist > APPROACH_ABOVE ? 1.0 : 0.8;
        for (int i = 0; i < 5; i++) {
            Vec3 want;
            if (dist < RETREAT_BELOW) {
                want = DefaultRandomPos.getPosAway(this.mob, 8, 4, target.position());
                if (want == null) continue;
            } else if (dist > APPROACH_ABOVE) {
                double j = (this.mob.getRandom().nextDouble() - 0.5) * 3.0;
                want = me.add(away.scale(-4.0)).add(side.scale(j));
            } else {
                double s = (this.mob.getRandom().nextBoolean() ? 1.0 : -1.0) * (2.0 + this.mob.getRandom().nextDouble() * 2.0);
                want = me.add(side.scale(s));
            }
            Vec3 stand = ShadowStep.findStand(level, this.mob, want.x, this.mob.getY(), want.z);
            if (stand == null || !this.nearHome(stand)) continue;
            this.mob.getNavigation().moveTo(stand.x, stand.y, stand.z, speed);
            return;
        }
        // No safe point: stand still.
    }

    private boolean nearHome(Vec3 pos) {
        BlockPos home = this.mob.getShipHomePos();
        if (home == null) return true;
        int r = PlundererAICommon.SHIP_HOME_RESTRICT_RADIUS;
        return pos.distanceToSqr(Vec3.atCenterOf(home)) <= (double) (r * r);
    }
}
