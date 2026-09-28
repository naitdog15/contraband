// New (SB2, no upstream equivalent, LEAD-PLAN-shared-boat.md SB2): passenger-side spotting for a two-Plunderer crew
// sharing a boat. Target relay only - no MOVE/LOOK flags and no navigation hints (BoatPathNavigation already drives
// the boat; the driver's own targeting/combat goals handle everything past "here is a target").
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.content.plunderer.PlundererEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.vehicle.Boat;
import org.jetbrains.annotations.Nullable;

public class BoatSpotterGoal extends Goal {
    private final PlundererEntity mob;

    public BoatSpotterGoal(PlundererEntity mob) {
        this.mob = mob;
        // deliberately no setFlags call: Goal defaults to no flags, and this goal must never contest MOVE/LOOK.
    }

    @Override
    public boolean canUse() {
        return driver() != null;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        PlundererEntity driver = driver();
        if (driver == null || driver.getTarget() != null) return;
        LivingEntity spotted = this.mob.getTarget();
        if (spotted == null || !spotted.isAlive()) return;
        // SB3: never friendly fire - a relayed target must never become the exception (defensive: this mob's own
        // target selectors never pick a Plunderer/ally in the first place).
        if (CombatRangePolicy.isAllied(this.mob, spotted)) return;
        // Sol review (2026-09-27, C3): the check above is only from the spotter's own point of view. isAllied's
        // isAlliedTo half is scoreboard-team-based and asymmetric (PlundererEntity doesn't override isAlliedTo, so
        // it inherits Entity's plain team check), so a target could in principle be hostile to the spotter but
        // allied to the driver via team setup; the relay must not hand the driver a target its own alliance/attack
        // rules would reject. Also gate on the driver's own canAttack (peaceful-difficulty players, invulnerable
        // targets, baby villagers via AbstractIllager#canAttack) before ever setting it as the driver's target.
        if (CombatRangePolicy.isAllied(driver, spotted) || !driver.canAttack(spotted)) return;
        driver.setTarget(spotted);
    }

    /**
     * The Plunderer driving the boat this mob rides as a (non-controlling) passenger, or null when this mob is the
     * driver itself, isn't riding a boat, or the boat's controller isn't a Plunderer (e.g. a Player - SB2 only
     * relays between two Plunderer crewmates).
     */
    @Nullable
    private PlundererEntity driver() {
        if (!(this.mob.getVehicle() instanceof Boat boat)) return null;
        LivingEntity captain = boat.getControllingPassenger();
        return captain != this.mob && captain instanceof PlundererEntity driver ? driver : null;
    }
}
