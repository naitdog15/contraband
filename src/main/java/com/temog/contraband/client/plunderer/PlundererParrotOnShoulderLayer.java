// Ported from Supplementaries 3.9.9
// net/mehvahdjukaar/supplementaries/client/renderers/entities/layers/PlundererParrotOnShoulderLayer.java
// (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits). A5 translation
// spec s3.7: same body as vanilla ParrotOnShoulderLayer with the entity type swapped; renderDancing (upstream
// :27-33) and the record_playing branch (upstream :49-52) dropped per plan (A5.md s1.3, dead dancing branch).
package com.temog.contraband.client.plunderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.temog.contraband.content.plunderer.PlundererEntity;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.ParrotModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ParrotRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Parrot;

public class PlundererParrotOnShoulderLayer<T extends PlundererEntity, A extends EntityModel<T>> extends RenderLayer<T, A> {
    private final ParrotModel model;

    public PlundererParrotOnShoulderLayer(RenderLayerParent<T, A> renderer, EntityModelSet modelSet) {
        super(renderer);
        this.model = new ParrotModel(modelSet.bakeLayer(ModelLayers.PARROT));
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffer, int light, T entity, float limbSwing,
                       float limbSwingAmount, float partialTicks, float ageInTicks, float netHeadYaw, float headPitch) {
        this.renderShoulder(pose, buffer, light, entity, limbSwing, limbSwingAmount, netHeadYaw, headPitch, true);
        this.renderShoulder(pose, buffer, light, entity, limbSwing, limbSwingAmount, netHeadYaw, headPitch, false);
    }

    private void renderShoulder(PoseStack pose, MultiBufferSource buffer, int light, T entity, float limbSwing,
                                float limbSwingAmount, float netHeadYaw, float headPitch, boolean left) {
        if (entity.isInvisible()) return;   // invisible Plunderlord/decoy: no floating parrot
        CompoundTag tag = left ? entity.getShoulderEntityLeft() : entity.getShoulderEntityRight();
        EntityType.byString(tag.getString("id")).filter(t -> t == EntityType.PARROT).ifPresent(t -> {
            pose.pushPose();
            pose.translate(left ? 0.4F : -0.4F, entity.isCrouching() ? -1.3F : -1.5F, 0.0F);
            Parrot.Variant variant = Parrot.Variant.byId(tag.getInt("Variant"));
            VertexConsumer vc = buffer.getBuffer(this.model.renderType(ParrotRenderer.getVariantTexture(variant)));
            this.model.renderOnShoulder(pose, vc, light, OverlayTexture.NO_OVERLAY, limbSwing, limbSwingAmount,
                    netHeadYaw, headPitch, entity.tickCount);
            pose.popPose();
        });
    }
}
