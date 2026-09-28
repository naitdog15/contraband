// New (Contraband), adapted from Supplementaries 3.9.9 reg/ModCreativeTabs.java:89-91.
package com.temog.contraband.content.pignata;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.registry.ContrabandCreativeTabs;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Items;
import net.minecraftforge.eventbus.api.IEventBus;

/**
 * E4 pignata: creative-only decoration, no recipe, no advancement. {@code ENABLED} gates only the creative-tab entry;
 * placed pignatas keep working and dropping regardless. The neighbour (Decorated Pot) is vanilla, so M0b's
 * Supplementaries single-tab redirect does not apply.
 */
public final class PignataFeature {
    private PignataFeature() {}

    public static void init(IEventBus modBus) {
        PignataRegistry.init();
        ContrabandCreativeTabs.addAfter(CreativeModeTabs.FUNCTIONAL_BLOCKS, () -> Items.DECORATED_POT,
                PignataRegistry.PIGNATA_ITEM, ContrabandConfig.Pignata.ENABLED);
    }
}
