// F1.1: translation spec s3.4. Cauldron washing for dyed baskets, same as Supplementaries does for the quiver
// (A:common/block/cauldron/CauldronBehaviorsManager.java:18). Structural (dyeing is always on), not config-gated.
package com.temog.contraband.content.lunchbasket;

import net.mehvahdjukaar.supplementaries.reg.ModRegistry;
import net.minecraft.core.cauldron.CauldronInteraction;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

public final class LunchBasketFeature {
    private LunchBasketFeature() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(LunchBasketFeature::onCommonSetup);
    }

    private static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> CauldronInteraction.WATER.put(ModRegistry.LUNCH_BASKET_ITEM.get(), CauldronInteraction.DYED_ITEM));
    }
}
