// Ported from Supplementaries 3.9.9 client/renderers/items/TileDelegateItemRenderer.java, specialised to the
// pignata (the generic class is 1.21-only Moonlight API; only E4 needs this shape today) (Supplementaries Team
// License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.client.pignata;

import com.google.common.base.Suppliers;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.temog.contraband.content.pignata.PignataBlockTile;
import com.temog.contraband.content.pignata.PignataRegistry;
import net.mehvahdjukaar.moonlight.api.client.ItemStackRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.util.function.Supplier;

/** Renders the item form (GUI, hand, ground, item frame) by delegating to the block entity renderer through a dummy,
 *  level-less tile. Keeps upstream's push/pop (dropping it, as Supplementaries 1.20's Enderman-head renderer does,
 *  leaks the transform onto the next item drawn). */
public class PignataItemRenderer extends ItemStackRenderer {
    private final Supplier<PignataBlockTile> dummyTile = Suppliers.memoize(() ->
            new PignataBlockTile(BlockPos.ZERO, PignataRegistry.PIGNATA.get().defaultBlockState()));

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext transformType, PoseStack poseStack,
                             MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        poseStack.pushPose();
        poseStack.translate(1, 0, 1);
        poseStack.mulPose(Axis.YP.rotationDegrees(180));
        Minecraft.getInstance().getBlockEntityRenderDispatcher()
                .renderItem(dummyTile.get(), poseStack, bufferSource, packedLight, packedOverlay);
        poseStack.popPose();
    }
}
