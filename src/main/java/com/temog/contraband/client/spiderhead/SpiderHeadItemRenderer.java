package com.temog.contraband.client.spiderhead;

import com.mojang.blaze3d.vertex.PoseStack;
import net.mehvahdjukaar.moonlight.api.client.ItemStackRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.model.SkullModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public class SpiderHeadItemRenderer extends ItemStackRenderer {
    private final SkullModel model = new SkullModel(Minecraft.getInstance().getEntityModels().bakeLayer(SpiderHeadModels.LAYER));

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        SpiderSkullBlockTileRenderer.renderWithEyes(null, 180.0F, 0.0F, pose, buffers, light, model);
    }
}
