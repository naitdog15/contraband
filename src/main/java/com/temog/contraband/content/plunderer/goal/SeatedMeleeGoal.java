// New (SB3, no upstream equivalent, LEAD-PLAN-shared-boat.md SB3): melee between two riders of the very same boat.
// No pathing - vanilla MeleeAttackGoal's createPath/isDone logic is fragile against a co-located target
// (shared-boat-analysis.md), so this goal only looks and swings, exactly like vanilla allows for seated combat.
//
// Sol review (2026-09-27, C1): flags used to be computed inside canUse() and cached in a mutable `driving` field.
// GoalSelector.tick() reads WrappedGoal#getFlags() to check MOVE/LOOK conflicts BEFORE calling canUse() (see
// GoalSelector.java:102, goalCanBeReplacedForAllFlags(wrappedgoal2, this.lockedFlags) && wrappedgoal2.canUse()), so
// on this goal's very first activation the flags Goal starts with (empty, from the constructor) are what gets
// checked, not the driver/passenger flags canUse() was about to set - the goal could steal MOVE/LOOK out from under
// a non-interruptable goal instead of being blocked. Worse, once running, canUse() is never called again (only
// canContinueToUse()), so if IAmTheCaptainGoal reseats a passenger as the new driver mid-run, the cached `driving`
// flag (and hence the locked flags and the halt behavior) goes stale. Fixed by splitting into two fixed-role
// instances (driver-mode / passenger-mode) with flags set once in the constructor; each instance only ever
// canUse()/canContinueToUse() for its own fixed role, so GoalSelector always sees the correct flags up front and a
// reseat simply lets the OTHER instance's canUse() pick the mob up on its next goalUpdate pass.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.content.plunderer.PlundererEntity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

public class SeatedMeleeGoal extends Goal {
    /** Vanilla melee cadence (MeleeAttackGoal's own hardcoded attackInterval). */
    private static final int ATTACK_INTERVAL = 20;

    private final PlundererEntity mob;
    // C1: fixed for this instance's lifetime, set once in the constructor - never recomputed in canUse().
    private final boolean driving;
    private int ticksUntilNextAttack;

    private SeatedMeleeGoal(PlundererEntity mob, boolean driving) {
        this.mob = mob;
        this.driving = driving;
        // Driver gets MOVE (to hard-stop the boat) + LOOK; a passenger only ever gets LOOK. Set here, once, so
        // GoalSelector's pre-canUse() flag-conflict check (goalCanBeReplacedForAllFlags) sees the real flags on
        // this goal's very first candidacy check, not an empty default set.
        this.setFlags(driving ? EnumSet.of(Flag.MOVE, Flag.LOOK) : EnumSet.of(Flag.LOOK));
    }

    /** Runs only while {@code mob} is the boat's controlling passenger (the seat that can hard-stop it). */
    public static SeatedMeleeGoal driver(PlundererEntity mob) {
        return new SeatedMeleeGoal(mob, true);
    }

    /** Runs only while {@code mob} is a non-controlling passenger (LOOK + attack only, never touches the boat). */
    public static SeatedMeleeGoal passenger(PlundererEntity mob) {
        return new SeatedMeleeGoal(mob, false);
    }

    @Override
    public boolean canUse() {
        if (this.mob.isRifleTaskActive()) return false;   // exclusive gunner rifle task
        // C1: require this instance's fixed role to match the mob's actual current seat, so the driver-mode and
        // passenger-mode instances are mutually exclusive and each only ever runs with its own correct flags.
        if (this.driving != (this.mob.getControlledVehicle() != null)) return false;
        return seatedTarget() != null;
    }

    @Override
    public boolean canContinueToUse() {
        if (this.mob.isRifleTaskActive()) return false;   // exclusive gunner rifle task
        if (this.driving != (this.mob.getControlledVehicle() != null)) return false;
        return seatedTarget() != null;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        this.ticksUntilNextAttack = 0;
        this.mob.setAggressive(true);
        if (this.driving && this.mob.getVehicle() instanceof Boat boat) {
            // hard stop: no pathing while this goal runs, and don't let the boat coast off under its own momentum.
            this.mob.getNavigation().stop();
            haltBoat(boat);
        }
    }

    @Override
    public void stop() {
        this.mob.setAggressive(false);
    }

    @Override
    public void tick() {
        LivingEntity target = seatedTarget();
        if (target == null) return;
        this.mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
        if (this.driving && this.mob.getVehicle() instanceof Boat boat) {
            haltBoat(boat);   // hold position every tick this goal owns MOVE
        }
        this.ticksUntilNextAttack = Math.max(this.ticksUntilNextAttack - 1, 0);
        if (this.ticksUntilNextAttack <= 0) {
            this.ticksUntilNextAttack = ATTACK_INTERVAL;
            this.mob.swing(InteractionHand.MAIN_HAND);
            this.mob.doHurtTarget(target);
        }
    }

    static void haltBoat(Boat boat) {
        Vec3 delta = boat.getDeltaMovement();
        boat.setDeltaMovement(0.0, delta.y, 0.0);
    }

    /**
     * The mob's live target, only when: it rides this same boat (a co-passenger - covers both "driver targets a
     * passenger" and "passenger targets its Player driver", since {@code BoardBoatGoal} only ever boards a player's
     * boat when that player is already the target), it is not an allied/friendly pick (SB3 - never friendly fire),
     * and {@link CombatRangePolicy#meleeEligible} (mounted range, 4.5) holds.
     */
    @Nullable
    private LivingEntity seatedTarget() {
        if (!(this.mob.getVehicle() instanceof Boat boat)) return null;
        LivingEntity target = this.mob.getTarget();
        if (target == null || !target.isAlive() || target.getVehicle() != boat) return null;
        if (CombatRangePolicy.isAllied(this.mob, target)) return null;
        if (!CombatRangePolicy.meleeEligible(this.mob, target)) return null;
        return target;
    }
}
