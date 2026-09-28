// F1.1 - mirrors Supplementaries 3.9.9 client/renderers/items/LunchBoxItemRenderer.java:34-38 (dyed / open-dyed
// GUI model). Translation spec s3.8.
package com.temog.contraband.mixin.client;

import com.llamalad7.mixinextras.sugar.Local;
import com.temog.contraband.client.lunchbasket.LunchBasketClient;
import com.temog.contraband.content.lunchbasket.LunchBasketDye;
import net.mehvahdjukaar.supplementaries.client.renderers.items.LunchBoxItemRenderer;
import net.mehvahdjukaar.supplementaries.reg.ClientRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(LunchBoxItemRenderer.class)
public abstract class LunchBoxItemRendererMixin {

    @ModifyArg(method = "renderByItem",                                                  // SRG m_108829_, remapped
            at = @At(value = "INVOKE",
                    target = "Lnet/mehvahdjukaar/moonlight/api/platform/ClientHelper;getModel(Lnet/minecraft/client/resources/model/ModelManager;Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/resources/model/BakedModel;",
                    remap = false),                                                      // Moonlight method
            index = 1)
    private ResourceLocation contraband$pickDyedModel(ResourceLocation original, @Local(argsOnly = true) ItemStack stack) {
        if (!LunchBasketDye.isDyed(stack)) return original;
        return ClientRegistry.LUNCH_BOX_OPEN_ITEM_MODEL.equals(original)
                ? LunchBasketClient.OPEN_DYED_ITEM_MODEL
                : LunchBasketClient.DYED_ITEM_MODEL;
    }
}
