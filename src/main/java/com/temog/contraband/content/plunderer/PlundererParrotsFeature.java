// A5 translation spec (docs/translation/A5.md) s3.6. Replaces Supplementaries 3.9.9
// common/events/ServerEvents.java:199-204 (goal wiring) and the NeoForge data map
// data/neoforge/data_maps/entity_type/parrot_imitations.json (Supplementaries Team License 1.5; redistribution
// permitted by the owner, see README credits).
package com.temog.contraband.content.plunderer;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.plunderer.goal.FollowLivingOwnerGoal;
import com.temog.contraband.content.plunderer.goal.ParrotAvengeOwnerGoal;
import com.temog.contraband.content.plunderer.goal.ParrotLandOnPlundererGoal;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.animal.Parrot;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

public final class PlundererParrotsFeature {
    private PlundererParrotsFeature() {}

    public static void init(IEventBus modBus) {
        PlundererParrotsRegistry.init();
        modBus.addListener(PlundererParrotsFeature::onCommonSetup);
        MinecraftForge.EVENT_BUS.addListener(PlundererParrotsFeature::onEntityJoin);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, PlundererParrotRevenge::onLivingDeath);
        MinecraftForge.EVENT_BUS.addListener(PlundererParrotCap::onLevelTick);
    }

    public static boolean isActive() {
        return ContrabandConfig.Plunderer.ENABLED.get() && ContrabandConfig.PlundererParrots.ENABLED.get();
    }

    /** MOB_SOUND_MAP (AT, s4.4) is a plain HashMap: mutate on the main thread only. Toggling `enabled` needs a restart. */
    private static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            if (isActive()) {
                Parrot.MOB_SOUND_MAP.put(PlundererRegistry.PLUNDERER.get(),
                        PlundererParrotsRegistry.PARROT_IMITATE_PLUNDERER.get());
            }
        });
    }

    private static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;                          // CONVENTIONS s10
        if (!isActive()) return;
        if (!(event.getEntity() instanceof Parrot parrot) || parrot.getType() != EntityType.PARROT) return;
        boolean hasLand = false, hasAvenge = false;
        for (WrappedGoal g : parrot.goalSelector.getAvailableGoals()) {       // idempotent (also runs on world reload)
            if (g.getGoal() instanceof ParrotLandOnPlundererGoal) hasLand = true;
            else if (g.getGoal() instanceof ParrotAvengeOwnerGoal) hasAvenge = true;
        }
        if (!hasLand) {
            parrot.goalSelector.addGoal(3, new ParrotLandOnPlundererGoal(parrot));   // upstream ServerEvents.java:202-203
            parrot.goalSelector.addGoal(2, new FollowLivingOwnerGoal(parrot, 1.0, 1.0F, 1.0F));
        }
        if (!hasAvenge) parrot.goalSelector.addGoal(1, new ParrotAvengeOwnerGoal(parrot));   // inert without a revenge target
        PlundererParrotRevenge.onParrotJoin(parrot, (ServerLevel) event.getLevel());
    }
}
