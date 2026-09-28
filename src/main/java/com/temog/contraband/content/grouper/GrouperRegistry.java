package com.temog.contraband.content.grouper;

import com.temog.contraband.registry.ContrabandRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.registries.RegistryObject;

/**
 * E5 registry entries (CONVENTIONS s4), as Supplementaries 3.9.9 reg/ModRegistry.java:582-586. Registered
 * unconditionally; grouper.enabled hides the recipe and the creative tab entry only.
 */
public final class GrouperRegistry {
    private GrouperRegistry() {}

    /** Prismarine's properties (strength 1.5/6, needs a pickaxe, cyan map colour); light 5 while the output is on. */
    public static final RegistryObject<Block> GROUPER = ContrabandRegistries.BLOCKS.register("grouper",
            () -> new GrouperBlock(BlockBehaviour.Properties.copy(Blocks.PRISMARINE)
                    .lightLevel(s -> s.getValue(GrouperBlock.MATCH) == GrouperMatch.NONE ? 0 : 5)));

    public static final RegistryObject<Item> GROUPER_ITEM = ContrabandRegistries.ITEMS.register("grouper",
            () -> new BlockItem(GROUPER.get(), new Item.Properties()));

    /** Called first from GrouperFeature.init: loads this class, so both entries are queued before RegisterEvent. */
    static void bootstrap() {}
}
