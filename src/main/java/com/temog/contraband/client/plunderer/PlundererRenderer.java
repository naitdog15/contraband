// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/client/renderers/entities/PlundererRenderer.java
// (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits). A1 translation
// spec s3 item 7: own texture constant (ModTextures.PLUNDERER -> Contraband.id(...)), own ModelLayerLocation
// (ClientRegistry.PLUNDERER_MODEL -> PlundererClient.PLUNDERER_LAYER). PlundererParrotOnShoulderLayer added by
// A5 (docs/translation/A5.md s3.8).
package com.temog.contraband.client.plunderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.PlundererVariant;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.IllagerRenderer;
import net.minecraft.resources.ResourceLocation;

public class PlundererRenderer extends IllagerRenderer<PlundererEntity> {
    public PlundererRenderer(EntityRendererProvider.Context context) {
        super(context, new PlundererModel(context.bakeLayer(PlundererClient.PLUNDERER_LAYER)), 0.5F);
        this.addLayer(new PlundererItemInHandRenderer<>(this, context.getItemInHandRenderer()));
        this.addLayer(new PlundererParrotOnShoulderLayer<>(this, context.getModelSet()));
    }

    @Override
    public void render(PlundererEntity entity, float entityYaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        this.model.getHat().visible = true;
        super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
    }

    @Override
    protected void scale(PlundererEntity entity, PoseStack poseStack, float partialTick) {
        super.scale(entity, poseStack, partialTick);   // vanilla illager 0.9375F
        float scale = scaleOf(entity.getVariant());
        this.shadowRadius = 0.5F * scale;
        if (scale != 1.0F) poseStack.scale(scale, scale, scale);
    }

    private static float scaleOf(PlundererVariant variant) {
        return switch (variant) {
            case CAPTAIN -> 1.1F;
            case BRUTE -> 1.05F;
            default -> 1.0F;
        };
    }

    /**
     * Returns the location of an entity's texture.
     */
    @Override
    public ResourceLocation getTextureLocation(PlundererEntity entity) {
        return entity.getVariant().texture();
    }
}
