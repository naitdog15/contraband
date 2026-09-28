// A3b: pillagers (and other vanilla illagers, tag contraband:can_use_cannon_boats) aim and fire a cannon boat's
// cannon when they are its controlling passenger; mirrors H/common/events/ServerEvents.java:221-225. D2 fixed: no
// early return for evokers (this listener has none to begin with).
package com.temog.contraband.content.raiderboats;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.cannonboat.CannonBoatEntity;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.goal.UseCannonBoatGoal;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.IEventBus;

public final class PillagerCannonBoatFeature {
    /** Upstream priority (H/common/events/ServerEvents.java:223). */
    static final int CANNON_GOAL_PRIORITY = 1;

    private PillagerCannonBoatFeature() {}

    public static void init(IEventBus modBus) {
        MinecraftForge.EVENT_BUS.addListener(PillagerCannonBoatFeature::onEntityJoin);
    }

    /** All three toggles: ai_tweaks.pillagers_use_cannon_boats AND the cannon boat's own fire gate (CannonBoat.ENABLED
     *  AND Supplementaries CANNON_ENABLED; upstream ServerEvents.java:221). Server thread, at use time only. Not used
     *  to gate registration (S3-4/Astra: enabled values gate behavior, never registration) -- only the goal's runtime
     *  supplier, so toggling any of the three off/on takes effect immediately without a rejoin. */
    public static boolean isEnabled() {
        return ContrabandConfig.AiTweaks.PILLAGERS_USE_CANNON_BOATS.get()
                && CannonBoatEntity.isFeatureEnabled();
    }

    private static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;                  // goals only registered server-side (Mob.java:134-136)
        if (!(event.getEntity() instanceof Mob mob)) return;
        if (mob instanceof PlundererEntity) return;                   // Plunderers add their own UseCannonBoatGoal (A2d)
        if (!mob.getType().is(RaiderBoatsTags.CAN_USE_CANNON_BOATS)) return;
        // CONVENTIONS s10 idempotency: skip if this mob already has a UseCannonBoatGoal (ours or, defensively, anyone else's)
        if (RaiderBoatsFeature.hasGoal(mob, UseCannonBoatGoal.class)) return;
        // gate re-checked on every canUse(): live config toggle and live tag membership (CONVENTIONS s6)
        mob.goalSelector.addGoal(CANNON_GOAL_PRIORITY,
                new UseCannonBoatGoal(mob, () -> isEnabled() && mob.getType().is(RaiderBoatsTags.CAN_USE_CANNON_BOATS)));
    }
}
