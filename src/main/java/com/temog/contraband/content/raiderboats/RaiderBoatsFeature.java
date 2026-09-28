package com.temog.contraband.content.raiderboats;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.goal.AbandonShipGoal;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.IEventBus;

public final class RaiderBoatsFeature {
    /** Upstream priority (H/J/common/events/ServerEvents.java:227). */
    static final int DISMOUNT_GOAL_PRIORITY = 3;

    public static void init(IEventBus modBus) {
        MinecraftForge.EVENT_BUS.addListener(RaiderBoatsFeature::onEntityJoin);
    }

    /** Server thread, at use time only. */
    public static boolean smartDismountEnabled() {
        return ContrabandConfig.AiTweaks.SMART_BOAT_DISMOUNT.get();
    }

    private static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;                  // Mob.registerGoals is server-only too (Mob.java:134-136)
        if (!(event.getEntity() instanceof Mob mob)) return;
        if (mob instanceof PlundererEntity) return;                   // it adds its own AbandonShipGoal (H/.../PlundererEntity.java:119)
        if (!smartDismountEnabled()) return;                          // CONVENTIONS s6: a disabled feature adds no goals
        if (!mob.getType().is(RaiderBoatsTags.CAN_DISMOUNT_BOATS)) return;
        if (hasGoal(mob, AbandonShipGoal.class)) return;               // idempotent (CONVENTIONS s10); also covers other AbandonShipGoal users
        mob.goalSelector.addGoal(DISMOUNT_GOAL_PRIORITY, new SmartBoatDismountGoal(mob));
        // NOTE: no evoker special case and no early return (fixes upstream D2, ServerEvents.java:216-220).
    }

    static boolean hasGoal(Mob mob, Class<?> type) {
        for (WrappedGoal w : mob.goalSelector.getAvailableGoals()) {
            if (type.isInstance(w.getGoal())) return true;
        }
        return false;
    }

    private RaiderBoatsFeature() {}
}
