package com.temog.contraband.client.spiderhead;

import com.mojang.blaze3d.vertex.PoseStack;
import com.temog.contraband.content.spiderhead.SpiderHeadRegistry;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.model.SkullModel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.WalkAnimationState;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.monster.ZombieVillager;

/** Mirrors vanilla CustomHeadLayer.render line-for-line (CustomHeadLayer.java:60-101, in the inline bundle) — H16. */
public class SpiderHeadEyesLayer<T extends LivingEntity, M extends EntityModel<T> & HeadedModel> extends RenderLayer<T, M> {
    private final float scaleX, scaleY, scaleZ;
    private final SkullModel model;

    public SpiderHeadEyesLayer(RenderLayerParent<T, M> parent, EntityModelSet models, float sx, float sy, float sz) {
        super(parent);
        this.scaleX = sx; this.scaleY = sy; this.scaleZ = sz;
        this.model = new SkullModel(models.bakeLayer(SpiderHeadModels.LAYER));
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (!entity.getItemBySlot(EquipmentSlot.HEAD).is(SpiderHeadRegistry.SPIDER_HEAD_ITEM.get())) return;
        // --- mirror CustomHeadLayer.render, CustomHeadLayer.java:60-101, exactly (in the inline bundle) ---
        pose.pushPose();
        pose.scale(scaleX, scaleY, scaleZ);
        boolean villager = entity instanceof Villager || entity instanceof ZombieVillager;
        if (entity.isBaby() && !(entity instanceof Villager)) {
            pose.translate(0.0F, 0.03125F, 0.0F);
            pose.scale(0.7F, 0.7F, 0.7F);
            pose.translate(0.0F, 1.0F, 0.0F);
        }
        this.getParentModel().getHead().translateAndRotate(pose);
        pose.scale(1.1875F, -1.1875F, -1.1875F);
        if (villager) pose.translate(0.0F, 0.0625F, 0.0F);
        pose.translate(-0.5D, 0.0D, -0.5D);
        WalkAnimationState walk = entity.getVehicle() instanceof LivingEntity v ? v.walkAnimation : entity.walkAnimation;
        SkullBlockRenderer.renderSkull(null, 180.0F, walk.position(partialTick), pose, buffers, LightTexture.FULL_BRIGHT,
                model, SpiderHeadRenderTypes.eyesZOffset(SpiderHeadModels.eyesTexture()));
        pose.popPose();
    }
}
