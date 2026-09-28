// Adapted from Supplementaries 3.9.9 reg/ModRegistry.java:724-732, reg/RegUtils.java:104-116 (Supplementaries Team
// License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.pignata;

import com.temog.contraband.registry.ContrabandRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.registries.RegistryObject;

/** E4 registry entries (CONVENTIONS s4). Registration is unconditional; the config gates the creative-tab entry only. */
public final class PignataRegistry {
    private PignataRegistry() {}

    public static final RegistryObject<Block> PIGNATA = ContrabandRegistries.BLOCKS.register("pignata",
            () -> new PignataBlock(BlockBehaviour.Properties.copy(Blocks.DECORATED_POT).noOcclusion()));

    public static final RegistryObject<Item> PIGNATA_ITEM = ContrabandRegistries.ITEMS.register("pignata",
            () -> new PignataItem(PIGNATA.get(), new Item.Properties()));

    public static final RegistryObject<BlockEntityType<PignataBlockTile>> PIGNATA_TILE =
            ContrabandRegistries.BLOCK_ENTITY_TYPES.register("pignata",
                    () -> BlockEntityType.Builder.of(PignataBlockTile::new, PIGNATA.get()).build(null));

    /** Forces class-loading before RegisterEvent (CONVENTIONS s4 step 3). */
    static void init() {}
}
