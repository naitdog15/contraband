// Ported from Supplementaries 3.9.9 common/entities/goals/UseCannonBoatGoal.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.core.cannon.CannonMount;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;

import static com.temog.contraband.content.plunderer.goal.MountedCannonAi.*;

public class UseCannonBoatGoal extends Goal {

    private final Mob mob;
    private final BooleanSupplier enabled;
    private final int maxUseTime;
    /** Baseline min range (16 by default); CombatRangePolicy.boatCannonMinRange may override it down to 4 (S2). */
    private final int minCannonRange;
    private final int shootingCooldownMin;
    private final int shootingCooldownMax;
    private final int maxTimeWithoutShooting;

    private int time;
    @Nullable private LivingEntity target;
    @Nullable private CannonMount cannon;
    private int igniteCannonCooldown;
    private int ticksSinceShot;
    // v3 boats: a Plunderer gunner whose every shot is refused (hull in the way, target on a galleon) backs off
    private long holdFireUntil;
    private int refusedTicks;
    private static final int MAX_REFUSED_TICKS = 60;
    private static final int REFUSED_BACKOFF = 100;

    /** @param enabled read in canUse(); Plunderer passes plunderer.use_cannon_boats, A3b its ai_tweaks key. */
    public UseCannonBoatGoal(Mob mob, BooleanSupplier enabled) {
        this(mob, enabled, MAX_USE_CANNON_BOAT, MIN_CANNON_RANGE,
                SHOOTING_COOLDOWN_MIN, SHOOTING_COOLDOWN_MAX, MAX_TIME_WITHOUT_SHOOTING);
    }

    public UseCannonBoatGoal(Mob mob, BooleanSupplier enabled, int maxDuration, int minRange,
                             int minShootingCooldown, int maxShootingCooldown, int maxTimeWithoutShooting) {
        this.mob = mob;
        this.enabled = enabled;
        this.maxUseTime = maxDuration;
        this.minCannonRange = minRange;
        this.shootingCooldownMin = minShootingCooldown;
        this.shootingCooldownMax = maxShootingCooldown;
        this.maxTimeWithoutShooting = maxTimeWithoutShooting;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (this.mob instanceof PlundererEntity rifleP && rifleP.isRifleTaskActive()) return false;   // exclusive gunner rifle task
        if (!this.enabled.getAsBoolean()) return false;
        if (this.mob instanceof PlundererEntity p) {
            if (!p.usesCrewBoatAi()) return false;                                 // v3 boats: Plunderlord excluded
            if (this.mob.level().getGameTime() < this.holdFireUntil) return false; // v3 boats: backing off after refused shots
            LivingEntity t = this.mob.getTarget();
            if (t != null && MountedCannonAi.isGalleonUnsafeTarget(p, t, null)) return false;   // v3 boats: never at a galleon
        }
        if (this.mob.getNavigation().isStuck()) return false;
        // S2: boat-cannon min range 16 -> 4, Plunderer shooters only (a Pillager here, via PillagerCannonBoatFeature,
        // always keeps this.minCannonRange unchanged - see CombatRangePolicy.boatCannonMinRange). Boat cannon is not
        // affected by S3 (below/flying).
        LivingEntity potentialTarget = this.mob.getTarget();
        int effectiveMinRange = CombatRangePolicy.boatCannonMinRange(this.mob, potentialTarget, this.minCannonRange);
        if (this.mob.getControlledVehicle() instanceof CannonMount mount
                && mount.isMountValid()
                && hasUsableAmmo(mount, this.mob)
                && hasValidTargetInCannonRange(this.mob, effectiveMinRange)) {
            this.cannon = mount;
            this.target = potentialTarget;
            return true;
        }
        return false;
    }

    // also calls canUse (Goal.canContinueToUse), which refreshes cannon and target
    @Override
    public boolean canContinueToUse() {
        if (this.mob instanceof PlundererEntity rifleP && rifleP.isRifleTaskActive()) return false;   // exclusive gunner rifle task
        return super.canContinueToUse() && this.time < this.maxUseTime && this.ticksSinceShot < this.maxTimeWithoutShooting;
    }

    @Override
    public void stop() {
        this.target = null;
        this.cannon = null;
        this.ticksSinceShot = 0;
        this.igniteCannonCooldown = 0;
        this.time = 0;
        this.refusedTicks = 0;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        if (this.cannon == null || this.target == null) return;   // defensive; canContinueToUse ran first
        this.time++;
        this.mob.getLookControl().setLookAt(this.target, 90, 90);
        this.ticksSinceShot++;
        if (this.igniteCannonCooldown > 0) this.igniteCannonCooldown--;
        boolean ready = this.igniteCannonCooldown <= 0 && !this.cannon.isOnCooldown() && !this.cannon.isFiring();
        if (aimAndShoot(this.cannon, this.mob, this.target, this.igniteCannonCooldown <= 0)) {
            this.igniteCannonCooldown = shootCooldown();
            this.ticksSinceShot = 0;
            this.refusedTicks = 0;
        } else if (this.mob instanceof PlundererEntity && ready && ++this.refusedTicks >= MAX_REFUSED_TICKS) {
            // v3 boats: every arc is blocked (own hull, mast): stop camping the cannon so pursuit or rope boarding can act.
            this.holdFireUntil = this.mob.level().getGameTime() + REFUSED_BACKOFF;
            this.refusedTicks = 0;
        }
    }

    private int shootCooldown() {
        return Mth.randomBetweenInclusive(this.mob.getRandom(), this.shootingCooldownMin, this.shootingCooldownMax);
    }
}
