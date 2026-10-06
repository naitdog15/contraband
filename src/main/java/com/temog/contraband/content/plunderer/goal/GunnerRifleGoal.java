// New (Gunner flintlock rifle, no upstream equivalent). Ranged attack for the GUNNER variant: a telegraphed hitscan
// (aim, lock + red laser, fire) followed by a long reload during which the gunner keeps its distance instead of
// charging in. Shot maths, muzzle flash and tracer are shared with the player's rifle via RifleBallistics.
// Same fixed-role split as SeatedMeleeGoal (flags set once in the constructor, see its class doc): onFoot owns
// MOVE+LOOK, seated owns LOOK only and only runs for a non-driving boat passenger, so a gunner at the wheel keeps
// UseCannonBoatGoal / BoatRestockGoal. Vanilla timing facts (GoalSelector polls canUse every 2nd tick, tick() runs
// every tick only with requiresUpdateEveryTick) mean every timer here counts in tick() or compares game time.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.PlundererVariant;
import com.temog.contraband.content.plunderer.weapon.PlundererWeaponRegistry;
import com.temog.contraband.content.plunderer.weapon.RifleBallistics;
import com.temog.contraband.content.plunderer.weapon.ShadowStep;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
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
    private long nextShotTick;
    private long yieldUntil;
    private long nextVolleyEval;
    private boolean volleyOk = true;
    private boolean finished;
    @Nullable
    private Vec3 aimPoint;

    private GunnerRifleGoal(PlundererEntity mob, boolean seated) {
        this.mob = mob;
        this.seated = seated;
        this.setFlags(seated ? EnumSet.of(Flag.LOOK) : EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    /** Runs only while the gunner is not riding anything. */
    public static GunnerRifleGoal onFoot(PlundererEntity mob) {
        return new GunnerRifleGoal(mob, false);
    }

    /** Runs only while the gunner is a non-controlling boat passenger (LOOK only, never steers). */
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
        this.finished = false;
        this.mob.setAggressive(true);
        this.mob.getNavigation().stop();
        // The desync extra applies to the first AIM only, so a squad's volleys do not land on the same tick.
        this.beginAim(this.mob.getRandom().nextInt(11));
    }

    private void beginAim(int extra) {
        this.phase = Phase.AIM;
        this.phaseTick = 0;
        this.noLosTicks = 0;
        this.aimPoint = null;
        this.mob.getNavigation().stop();
        this.aimLength =(this.mob.level().getDifficulty() == Difficulty.HARD ? 20 : 24) + extra;
        this.mob.setAction(PlundererEntity.ACTION_AIM_RIFLE);
        this.mob.level().playSound(null, this.mob.getX(), this.mob.getY(), this.mob.getZ(), SoundEvents.FLINTANDSTEEL_USE,
                SoundSource.HOSTILE, 0.8F, 1.0F);
    }

    @Override
    public void stop() {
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
        this.mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
        double distSqr = this.mob.distanceToSqr(target);

        // Melee fallback: cornered (the retreat is not working) for 1.5 s hands over to the rifle-butt melee goal.
        this.closeTicks = distSqr < 3.5 * 3.5 ? this.closeTicks + 1 : Math.max(0, this.closeTicks - 1);
        if (this.closeTicks >= 30) {
            this.yieldUntil = level.getGameTime() + 60;
            this.closeTicks = 0;
            return;   // canContinueToUse now fails on the yield
        }

        this.phaseTick++;
        if (this.phase == Phase.AIM) this.tickAim(level, target);
        else this.tickReload(level, target, Math.sqrt(distSqr));
    }

    private void tickAim(ServerLevel level, LivingEntity target) {
        this.noLosTicks = this.mob.hasLineOfSight(target) ? 0 : this.noLosTicks + 1;
        if (this.noLosTicks > 10) {
            // Lost sight mid-aim: no shot, short reload, then re-check.
            this.nextShotTick = level.getGameTime() + 20;
            this.startReload(20);
            return;
        }
        Vec3 dir = this.mob.getLookAngle();
        int remaining = this.aimLength - this.phaseTick;
        if (this.phaseTick % 4 == 0) {
            Vec3 m = RifleBallistics.muzzlePos(this.mob, dir);
            level.sendParticles(ParticleTypes.CRIT, m.x, m.y, m.z, 2, 0.05, 0.05, 0.05, 0.1);
        }
        if (remaining == LOCK_LEAD) {
            this.aimPoint = target.getEyePosition().subtract(0.0, 0.25, 0.0);   // torso
            level.playSound(null, this.mob.getX(), this.mob.getY(), this.mob.getZ(), SoundEvents.TRIPWIRE_CLICK_ON,
                    SoundSource.HOSTILE, 0.8F, 1.4F);
        }
        if (this.aimPoint != null && remaining <= LOCK_LEAD && remaining % 2 == 0) {
            Vec3 dirToAim = this.aimPoint.subtract(this.mob.getEyePosition());
            if (dirToAim.lengthSqr() > 1.0E-6) {
                RifleBallistics.aimLine(level, RifleBallistics.muzzlePos(this.mob, dirToAim.normalize()), this.aimPoint);
            }
        }
        if (this.phaseTick >= this.aimLength) this.fire(level);
    }

    private void fire(ServerLevel level) {
        Vec3 aim = this.aimPoint != null ? this.aimPoint : this.mob.getTarget().getEyePosition().subtract(0.0, 0.25, 0.0);
        float damage = switch (level.getDifficulty()) {
            case EASY -> 4.0F;
            case HARD -> 8.0F;
            default -> 6.0F;
        };
        // Runs on to SHOT_RANGE past the aim point, so only a sidestep or cover after the lock dodges it.
        RifleBallistics.fireAndTrace(level, this.mob, this.mob.getEyePosition(), aim, damage, SHOT_RANGE, false);
        this.mob.swing(InteractionHand.MAIN_HAND);
        this.mob.setAction(PlundererEntity.ACTION_NONE);
        int reload = switch (level.getDifficulty()) {
            case EASY -> 100;
            case HARD -> 60;
            default -> 80;
        };
        this.nextShotTick = level.getGameTime() + reload;   // canUse enforces the reload even if the goal stops mid-reload
        this.startReload(reload);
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
            level.playSound(null, this.mob.getX(), this.mob.getY(), this.mob.getZ(), SoundEvents.CROSSBOW_LOADING_START,
                    SoundSource.HOSTILE, 0.8F, 1.0F);
        } else if (this.phaseTick == 50) {
            level.playSound(null, this.mob.getX(), this.mob.getY(), this.mob.getZ(), SoundEvents.CROSSBOW_LOADING_MIDDLE,
                    SoundSource.HOSTILE, 0.8F, 1.0F);
        }
        if (!this.seated) this.reposition(level, target, dist);
        if (this.phaseTick >= this.reloadLength) {
            if (this.mob.hasLineOfSight(target)) this.beginAim(0);
            else this.finished = true;   // no shot line: end, melee/pathing re-establishes LOS and canUse re-arms
        }
    }

    /** Keeps the 8-16 block band while reloading. Every destination goes through ShadowStep.findStand (dry floor). */
    private void reposition(ServerLevel level, LivingEntity target, double dist) {
        boolean band = dist >= RETREAT_BELOW && dist <= APPROACH_ABOVE;
        if (band ? this.phaseTick % 30 != 1 : this.phaseTick % 10 != 1) return;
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
