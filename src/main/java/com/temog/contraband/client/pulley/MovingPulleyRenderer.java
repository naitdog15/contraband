// Ported from Supplementaries 3.9.9 common/client/renderers/tiles/MovingPulleyRenderer.java (Supplementaries Team
// License 1.5; redistribution permitted by the owner, see README credits), adapted to the 1.20.1 slidy-block render
// shape (src120/client/renderers/tiles/SlidyBlockRenderer.java). Deviation from head: implements
// BlockEntityRenderer<MovingPulleyBlockEntity> directly instead of extending PistonHeadRenderer, because Quark
// 1.20.1's PistonTileEntityRendererMixin HEAD-cancels PistonHeadRenderer.render for any EntityBlock and draws an
// empty copy of the carried BE (translation/D5.md s3a item 9). Carried-BE draw is our own port of the 1.21 head's
// PistonHeadRendererMixin semantics.
package com.temog.contraband.client.pulley;

import com.mojang.blaze3d.vertex.PoseStack;
import com.temog.contraband.content.pulley.MovingPulleyBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.ForgeHooksClient;

public class MovingPulleyRenderer implements BlockEntityRenderer<MovingPulleyBlockEntity> {
    private final BlockRenderDispatcher blockRenderer;

    public MovingPulleyRenderer(BlockEntityRendererProvider.Context ctx) {
        this.blockRenderer = ctx.getBlockRenderDispatcher();
    }

    @Override
    public void render(MovingPulleyBlockEntity be, float pt, PoseStack pose, MultiBufferSource buffer, int light, int overlay) {
        Level level = be.getLevel();
        if (level == null || be.getDirection() == null) return;

        BlockState moved = be.getMovedState();
        if (!moved.isAir()) {
            pose.pushPose();
            pose.translate(be.getXOff(pt), be.getYOff(pt), be.getZOff(pt));
            if (moved.getRenderShape() == RenderShape.MODEL) {          // vanilla else-branch, PistonHeadRenderer.java:52-53
                var lightPos = be.getBlockPos().relative(be.getMovementDirection().getOpposite());
                ModelBlockRenderer.enableCaching();
                ForgeHooksClient.renderPistonMovedBlocks(lightPos, moved, pose, buffer, level, false, overlay, this.blockRenderer);
                ModelBlockRenderer.clearCache();
            }
            renderCarried(be, pt, pose, buffer, light, overlay);        // D3 renderer mixin semantics, own
            pose.popPose();
        }

        BlockState leading = be.getLeadingState();                      // H MovingPulleyRenderer.java:36-55
        if (leading != null && !leading.isAir()) {
            Direction dir = be.getDirection();
            float p = be.getProgress(pt);
            float adj = be.isExtendPhantom() ? p - 2.0F : p;
            pose.pushPose();
            pose.translate(adj * dir.getStepX(), adj * dir.getStepY(), adj * dir.getStepZ());
            ForgeHooksClient.renderPistonMovedBlocks(be.getBlockPos(), leading, pose, buffer, level, false, overlay, this.blockRenderer);
            pose.popPose();
        }
    }

    private void renderCarried(MovingPulleyBlockEntity be, float pt, PoseStack pose, MultiBufferSource buffer, int light, int overlay) {
        BlockEntity carried = be.getOrCreateRenderBlockEntity();
        if (carried == null) return;
        BlockEntityRenderer<BlockEntity> r = Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(carried);
        if (r == null) return;
        PoseStack.Pose saved = pose.last();
        try {
            r.render(carried, pt, pose, buffer, light, overlay);
        } catch (Exception e) {
            while (pose.last() != saved) pose.popPose();                // same guard idea as Quark's QuarkPistonBlockEntityRenderer.renderTESafely
            be.markRenderBlockEntityBroken();
        }
    }

    @Override
    public int getViewDistance() {
        return 68;
    }
}
