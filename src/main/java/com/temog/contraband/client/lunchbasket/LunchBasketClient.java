// F1.1: translation spec s3.10.
package com.temog.contraband.client.lunchbasket;

import com.temog.contraband.Contraband;
import com.temog.contraband.content.lunchbasket.LunchBasketDye;
import net.mehvahdjukaar.supplementaries.reg.ModRegistry;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

public final class LunchBasketClient {
    public static final ResourceLocation DYED_ITEM_MODEL = Contraband.id("item/lunch_basket_gui_dyed");
    public static final ResourceLocation OPEN_DYED_ITEM_MODEL = Contraband.id("item/lunch_basket_gui_open_dyed");

    private LunchBasketClient() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(LunchBasketClient::onRegisterAdditional);
        modBus.addListener(LunchBasketClient::onItemColors);
        modBus.addListener(LunchBasketClient::onBlockColors);
        modBus.addListener(LunchBasketClient::onClientSetup);
        modBus.addListener(LunchBasketClient::onBakingCompleted);
    }

    private static void onRegisterAdditional(ModelEvent.RegisterAdditional e) {
        e.register(DYED_ITEM_MODEL);
        e.register(OPEN_DYED_ITEM_MODEL);
    }

    private static void onItemColors(RegisterColorHandlersEvent.Item e) {        // H:reg/ClientRegistry.java:535-537
        e.register((stack, tint) -> tint == 1 ? LunchBasketDye.colorOr(stack, LunchBasketDye.DEFAULT_CLOTH_COLOR) : -1,
                ModRegistry.LUNCH_BASKET_ITEM.get());
    }

    private static void onBlockColors(RegisterColorHandlersEvent.Block e) {      // H:reg/ClientRegistry.java:525
        e.register(new LunchBasketBlockColor(), ModRegistry.LUNCH_BASKET.get());
    }

    private static void onClientSetup(FMLClientSetupEvent e) {                   // H:reg/ClientRegistry.java:298-299
        e.enqueueWork(() -> ItemProperties.register(ModRegistry.LUNCH_BASKET_ITEM.get(),
                new ResourceLocation("supplementaries", "dyed"),
                (stack, level, entity, seed) -> LunchBasketDye.isDyed(stack) ? 1.0F : 0.0F));
    }

    // Self-check for the blockstate override (R1): a dyed state must bake to a model with tint-index-1 quads.
    private static void onBakingCompleted(ModelEvent.BakingCompleted e) {
        BlockState dyed = ModRegistry.LUNCH_BASKET.get().defaultBlockState().setValue(LunchBasketDye.DYED, true);
        BakedModel m = e.getModels().get(BlockModelShaper.stateToModelLocation(dyed));
        if (m == null || !hasTintOne(m, dyed)) {
            Contraband.LOGGER.warn("[Contraband] F1.1: supplementaries:blockstates/lunch_basket.json from Contraband did not win; "
                    + "placed dyed lunch baskets will render undyed (see REVIEWED-PLAN H13 fallback)");
        }
    }

    private static boolean hasTintOne(BakedModel m, BlockState s) {
        RandomSource r = RandomSource.create(42L);
        for (Direction d : Direction.values()) for (BakedQuad q : m.getQuads(s, d, r)) if (q.getTintIndex() == 1) return true;
        for (BakedQuad q : m.getQuads(s, null, r)) if (q.getTintIndex() == 1) return true;
        return false;
    }
}
