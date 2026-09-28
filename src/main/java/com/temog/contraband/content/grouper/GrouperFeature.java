package com.temog.contraband.content.grouper;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.registry.ContrabandCreativeTabs;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Items;
import net.minecraftforge.eventbus.api.IEventBus;

/**
 * E5 Grouper (Supplementaries 3.9.9): a redstone block that compares the blocks, or with open sides the entities, on
 * its left and right and powers the block behind it (GrouperBlock). The block and its item register unconditionally
 * (GrouperRegistry); grouper.enabled hides the recipe, its recipe advancement and the creative tab entry, and groupers
 * already placed keep working.
 */
public final class GrouperFeature {
    private GrouperFeature() {}

    /** Creative tab: Redstone Blocks, right after the Observer (3.9.9 reg/ModCreativeTabs.java:378-380). */
    public static void init(IEventBus modBus) {
        GrouperRegistry.bootstrap();
        ContrabandCreativeTabs.addAfter(CreativeModeTabs.REDSTONE_BLOCKS, () -> Items.OBSERVER,
                GrouperRegistry.GROUPER_ITEM, ContrabandConfig.Grouper.ENABLED);
    }
}
