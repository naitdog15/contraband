// B3 feature bootstrap
package com.temog.contraband.content.cannonfire;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.core.cannon.PendingShooter;
import com.temog.contraband.hooks.TagReloadHooks;
import net.mehvahdjukaar.supplementaries.common.block.blocks.CannonBlock;
import net.mehvahdjukaar.supplementaries.common.block.blocks.TrappedPresentBlock;
import net.mehvahdjukaar.supplementaries.common.block.fire_behaviors.IFireItemBehavior;
import net.mehvahdjukaar.supplementaries.reg.ModEntities;
import net.mehvahdjukaar.supplementaries.reg.ModRegistry;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Items;
import net.minecraftforge.eventbus.api.IEventBus;

public final class CannonFireFeature {
    private CannonFireFeature() {}

    public static void init(IEventBus modBus) {
        PendingShooter.init();
        // Runs on both tag-update causes: in singleplayer the client-thread pass of Supplementaries' rebuild
        // clears the same static maps again (FireBehaviorsManager.java:21-22), so a server-only hook would be wiped.
        TagReloadHooks.register("B3", access -> registerBehaviours());
    }

    private static void registerBehaviours() {
        if (!ContrabandConfig.CannonFire.ENABLED.get()) return;
        IFireItemBehavior armorStand = new SpawnMobBehavior(EntityType.ARMOR_STAND);   // H/.../FireBehaviorsManager.java:56
        CannonBlock.registerBehavior(Items.ARMOR_STAND, armorStand);                    // :97
        TrappedPresentBlock.registerBehavior(Items.ARMOR_STAND, armorStand);            // :96
        CannonBlock.registerBehavior(ModRegistry.HAT_STAND.get(),
                new SpawnMobBehavior(ModEntities.HAT_STAND.get()));                     // :94
        // presents keep Supplementaries' SkibidiBehavior for the hat stand (:93; A/.../FireBehaviorsManager.java:62)
    }
}
