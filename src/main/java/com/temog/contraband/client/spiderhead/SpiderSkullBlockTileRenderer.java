package com.temog.contraband.client.spiderhead;

import com.temog.contraband.content.spiderhead.SpiderSkullBlockTile;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.client.model.SkullModel;
import net.minecraft.client.model.SkullModelBase;
import net.minecraft.world.level.block.state.properties.RotationSegment;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.WallSkullBlock;
import net.minecraft.world.level.block.state.BlockState;
import com.mojang.blaze3d.vertex.PoseStack;

import javax.annotation.Nullable;

public class SpiderSkullBlockTileRenderer implements BlockEntityRenderer<SpiderSkullBlockTile> {
    private final SkullModel model;

    public SpiderSkullBlockTileRenderer(BlockEntityRendererProvider.Context ctx) {
        this.model = new SkullModel(ctx.getModelSet().bakeLayer(SpiderHeadModels.LAYER));
    }

    @Override
    public void render(SpiderSkullBlockTile be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        BlockState state = be.getBlockState();
        boolean wall = state.getBlock() instanceof WallSkullBlock;
        Direction dir = wall ? state.getValue(WallSkullBlock.FACING) : null;
        int segment = wall ? RotationSegment.convertToSegment(dir.getOpposite()) : state.getValue(SkullBlock.ROTATION);
        renderWithEyes(dir, RotationSegment.convertToDegrees(segment), be.getAnimation(partialTick), pose, buffers, light, model);
    }                                                                     // rotation maths = vanilla SkullBlockRenderer.java:67-76

    /** Base pass with plain cutout (NOT the z-offset type), then the eyes; shared with the item renderer. */
    public static void renderWithEyes(@Nullable Direction dir, float yRot, float anim, PoseStack pose,
                                      MultiBufferSource buffers, int light, SkullModelBase model) {
        SkullBlockRenderer.renderSkull(dir, yRot, anim, pose, buffers, light, model,
                RenderType.entityCutoutNoCull(SpiderHeadModels.texture()));
        SkullBlockRenderer.renderSkull(dir, yRot, anim, pose, buffers, LightTexture.FULL_BRIGHT, model,
                RenderType.eyes(SpiderHeadModels.eyesTexture()));
    }
}
