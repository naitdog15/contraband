package com.temog.contraband.content.barnacles;

import com.temog.contraband.registry.ContrabandRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.registries.RegistryObject;

/**
 * C3 registry entries (CONVENTIONS s4), as Supplementaries 3.9.9 reg/ModRegistry.java:1263-1270 and
 * reg/ModWorldgen.java:43-44. Registered unconditionally; barnacles.enabled only stops new generation and hides the
 * creative tab entry.
 */
public final class BarnaclesRegistry {
    private BarnaclesRegistry() {}

    public static final RegistryObject<BarnaclesBlock> BARNACLES = ContrabandRegistries.BLOCKS.register("barnacles",
            () -> new BarnaclesBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_LIGHT_GRAY)
                    .strength(0.4f)
                    .sound(SoundType.CORAL_BLOCK)
                    .noOcclusion()
                    .noCollission()
                    .pushReaction(PushReaction.DESTROY)));

    public static final RegistryObject<Item> BARNACLES_ITEM = ContrabandRegistries.ITEMS.register("barnacles",
            () -> new BlockItem(BARNACLES.get(), new Item.Properties()));

    public static final RegistryObject<BarnaclesMultifaceGrowthFeature> BARNACLES_GROWTH =
            ContrabandRegistries.FEATURES.register("barnacles_multiface_growth", BarnaclesMultifaceGrowthFeature::new);

    /** Called first from BarnaclesFeature.init: loads this class, so all three entries are queued before RegisterEvent. */
    static void bootstrap() {}
}
