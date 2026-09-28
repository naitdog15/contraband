package com.temog.contraband.content.flags;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.registry.ContrabandCreativeTabs;
import net.mehvahdjukaar.supplementaries.configs.CommonConfigs;
import net.mehvahdjukaar.supplementaries.reg.ModConstants;
import net.mehvahdjukaar.supplementaries.reg.ModRegistry;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.eventbus.api.IEventBus;

import java.util.List;
import java.util.function.Supplier;

/**
 * Adds the Ominous Flag (E10) to the Functional Blocks creative tab, right after the last Supplementaries flag.
 * No mixin, no client class, no registry entry: the flag it builds is an NBT-carrying stack of an existing
 * Supplementaries block (see {@link OminousFlag}).
 */
public final class FlagsFeature {
    private FlagsFeature() {}

    public static void init(IEventBus modBus) {
        ContrabandCreativeTabs.addStacksAfter(CreativeModeTabs.FUNCTIONAL_BLOCKS, FlagsFeature::lastFlag,
                () -> List.of(OminousFlag.create()), FlagsFeature::ominousFlagEnabled);
    }

    /** Read at event time only (CommonConfigs.isEnabled throws before Supp's spec loads, A CommonConfigs.java:1349). */
    public static boolean ominousFlagEnabled() {
        return ContrabandConfig.Flags.ENABLED.get() && CommonConfigs.isEnabled(ModConstants.FLAG_NAME);
    }

    /** Last flag in Supp's creative order (FLAGS is a linked map in SORTED_COLORS order, A RegUtils.java:174). */
    private static ItemLike lastFlag() {
        Supplier<Block> last = null;
        for (Supplier<Block> s : ModRegistry.FLAGS.values()) last = s;
        return last != null ? last.get() : Items.PINK_BANNER;
    }
}
