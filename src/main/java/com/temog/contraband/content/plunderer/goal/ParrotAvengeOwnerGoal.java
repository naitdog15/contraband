// New (plunderer v3, parrots lane). A parrot flies at whoever killed its first owner and pecks them now and then.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.plunderer.PlundererParrotRevenge;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Parrot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.EnumSet;

/**
 * Priority 1, MOVE only: it sits under vanilla PanicGoal (a hit parrot flees for ~5 s, then resumes) and over wander
 * and follow. Vanilla parrots have no ATTACK_DAMAGE, so the peck is a direct hurt() with a cooldown. Look is set from
 * tick() rather than claimed as a flag, so it never has to wait for LookAtPlayerGoal (same priority) to release.
 */
public class ParrotAvengeOwnerGoal extends Goal {
    private static final double GIVE_UP_DIST_SQR = 48.0 * 48.0;   // canUse: hostility ends
    private static final double FAR_DIST_SQR = 24.0 * 24.0;       // counts "far" ticks
    private static final int FAR_GIVE_UP_TICKS = 200;             // 10 s continuously far: hostility ends
    private static final double SWOOP_DIST_SQR = 4.0 * 4.0;       // inside this, steer with the move control
    private static final int PECK_COOLDOWN_MIN = 30;              // plus nextInt(15)
    private static final int RETREAT_TICKS = 12;                  // hover off after each peck

    private final Parrot parrot;
    @Nullable private LivingEntity target;
    private int recalc;
    private int cooldown;
    private int farTicks;
    private int retreatTicks;
    @Nullable private Vec3 retreatPos;

    public ParrotAvengeOwnerGoal(Parrot parrot) {
        this.parrot = parrot;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    /** Ends the revenge (and returns null) on tame, timeout, dead or far target; null without clearing when unresolved. */
    @Nullable
    private LivingEntity resolveTarget() {
        if (!(this.parrot.level() instanceof ServerLevel sl)) return null;
        if (!PlundererParrotRevenge.isAvenging(this.parrot) || !PlundererParrotRevenge.enabled()) return null;
        CompoundTag data = this.parrot.getPersistentData();
        if (this.parrot.isTame() || sl.getGameTime() > data.getLong(PlundererParrotRevenge.UNTIL_KEY)) {
            PlundererParrotRevenge.clear(this.parrot);
            return null;
        }
        Entity e = sl.getEntity(data.getUUID(PlundererParrotRevenge.TARGET_KEY));
        if (e == null) return null;                          // logged out or unloaded: idle, the timeout still applies
        if (!(e instanceof LivingEntity le) || !le.isAlive() || le.isRemoved()
                || le instanceof Player p && (p.isCreative() || p.isSpectator())
                || this.parrot.distanceToSqr(le) > GIVE_UP_DIST_SQR) {
            PlundererParrotRevenge.clear(this.parrot);
            return null;
        }
        return le;
    }

    private boolean free() {
        return !this.parrot.isOrderedToSit() && !this.parrot.isPassenger() && !this.parrot.isLeashed();
    }

    @Override
    public boolean canUse() {
        return this.free() && (this.target = this.resolveTarget()) != null;
    }

    @Override
    public boolean canContinueToUse() {
        if (!this.free()) return false;
        if (this.farTicks >= FAR_GIVE_UP_TICKS) {
            PlundererParrotRevenge.clear(this.parrot);
            return false;
        }
        return (this.target = this.resolveTarget()) != null;
    }

    @Override
    public void start() {
        this.recalc = 0;
        this.cooldown = 10;
        this.farTicks = 0;
        this.retreatTicks = 0;
    }

    @Override
    public void stop() {                                     // NBT stays: panic interrupts through here too
        this.target = null;
        this.retreatPos = null;
        this.parrot.getNavigation().stop();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        LivingEntity target = this.target;
        if (target == null) return;
        this.parrot.getLookControl().setLookAt(target, 30.0F, 30.0F);
        double d = this.parrot.distanceToSqr(target);
        this.farTicks = d > FAR_DIST_SQR ? this.farTicks + 1 : 0;

        if (this.retreatTicks > 0 && this.retreatPos != null) {
            this.retreatTicks--;
            this.parrot.getMoveControl().setWantedPosition(this.retreatPos.x, this.retreatPos.y, this.retreatPos.z, 1.0);
        } else if (d > SWOOP_DIST_SQR) {
            if (--this.recalc <= 0) {
                this.recalc = this.adjustedTickDelay(10);
                this.parrot.getNavigation().moveTo(target, 1.2);
            }
        } else {
            this.parrot.getNavigation().stop();
            this.parrot.getMoveControl().setWantedPosition(target.getX(), target.getY() + target.getBbHeight() * 0.85,
                    target.getZ(), 1.2);                     // head height
        }

        if (--this.cooldown <= 0 && this.retreatTicks == 0
                && this.parrot.getBoundingBox().inflate(0.5).intersects(target.getBoundingBox())
                && this.parrot.hasLineOfSight(target)) {
            float dmg = ContrabandConfig.PlundererParrots.AVENGE_DAMAGE.get().floatValue();
            if (dmg > 0.0F) target.hurt(this.parrot.damageSources().mobAttack(this.parrot), dmg);   // no ATTACK_DAMAGE: not doHurtTarget
            this.parrot.level().playSound(null, this.parrot.getX(), this.parrot.getY(), this.parrot.getZ(),
                    SoundEvents.PARROT_FLY, this.parrot.getSoundSource(), 0.8F, 1.3F);
            this.cooldown = PECK_COOLDOWN_MIN + this.parrot.getRandom().nextInt(15);
            this.retreatTicks = RETREAT_TICKS;
            this.retreatPos = target.position().add((this.parrot.getRandom().nextDouble() - 0.5) * 5.0,
                    target.getBbHeight() + 1.5, (this.parrot.getRandom().nextDouble() - 0.5) * 5.0);
        }
    }
}
