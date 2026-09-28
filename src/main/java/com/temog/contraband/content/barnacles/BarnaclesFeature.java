package com.temog.contraband.content.barnacles;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.registry.ContrabandCreativeTabs;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Items;
import net.minecraftforge.eventbus.api.IEventBus;

/** C3 bootstrap: registers the block/item/feature type and the creative-tab entry. */
public final class BarnaclesFeature {
    private BarnaclesFeature() {}

    public static void init(IEventBus modBus) {
        BarnaclesRegistry.bootstrap();
        // Upstream-exact anchor (H/reg/ModCreativeTabs.java:167-169): just before Sea Pickle in Natural Blocks.
        ContrabandCreativeTabs.addBefore(CreativeModeTabs.NATURAL_BLOCKS, () -> Items.SEA_PICKLE,
                BarnaclesRegistry.BARNACLES_ITEM, ContrabandConfig.Barnacles.ENABLED);
    }

    /** Gate read by BarnaclesMultifaceGrowthFeature.place() (CONVENTIONS s4/s6: never gate registration). */
    public static boolean isActive() {
        return ContrabandConfig.Barnacles.ENABLED.get();
    }
}
