package com.temog.contraband.content.raiderboats;

import com.temog.contraband.content.plunderer.goal.AbandonShipGoal;
import net.minecraft.world.entity.Mob;

/** A2ab's AbandonShipGoal, gated live on config + tag (CONVENTIONS s10: goals re-check config and tags in canUse). */
public class SmartBoatDismountGoal extends AbandonShipGoal {

    public SmartBoatDismountGoal(Mob mob) {
        super(mob);
    }

    @Override
    public boolean canUse() {
        return this.mob.isPassenger()                                     // cheap early-out: runs every selector tick
                && RaiderBoatsFeature.smartDismountEnabled()
                && this.mob.getType().is(RaiderBoatsTags.CAN_DISMOUNT_BOATS) // survives /reload tag edits
                && super.canUse();
    }
}
