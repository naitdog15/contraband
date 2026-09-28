package com.temog.contraband.client.spiderhead;

import com.temog.contraband.Contraband;
import com.temog.contraband.config.ContrabandClientConfig;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.resources.ResourceLocation;

public final class SpiderHeadModels {
    private SpiderHeadModels() {}

    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Contraband.id("spider_head"), "main");
    public static final ResourceLocation TEXTURE = Contraband.id("textures/entity/spider_head.png");
    public static final ResourceLocation EYES_TEXTURE = Contraband.id("textures/entity/spider_head_eyes.png");
    // config-diff LEAD-DECISIONS #4: vanilla spider skin, used when CLIENT tweaks.
    // enderman_and_spider_head_texture_pack_support is on, mirroring what Supplementaries 3.9.9's own dynamic
    // resource-pack generation does for its spider head (ModClientDynamicResources.java:306-313: re-samples these
    // exact two vanilla textures onto the head). Contraband swaps at render time instead of regenerating assets.
    public static final ResourceLocation VANILLA_TEXTURE = new ResourceLocation("minecraft", "textures/entity/spider/spider.png");
    public static final ResourceLocation VANILLA_EYES_TEXTURE = new ResourceLocation("minecraft", "textures/entity/spider_eyes.png");

    /** The texture a Spider Head should render with right now, honouring the texture-pack-support toggle. */
    public static ResourceLocation texture() {
        return ContrabandClientConfig.Tweaks.ENDERMAN_AND_SPIDER_HEAD_TEXTURE_PACK_SUPPORT.get() ? VANILLA_TEXTURE : TEXTURE;
    }

    /** The eyes texture a Spider Head should render with right now, honouring the texture-pack-support toggle. */
    public static ResourceLocation eyesTexture() {
        return ContrabandClientConfig.Tweaks.ENDERMAN_AND_SPIDER_HEAD_TEXTURE_PACK_SUPPORT.get() ? VANILLA_EYES_TEXTURE : EYES_TEXTURE;
    }

    // H/reg/ClientRegistry.java:564-571 verbatim (the offset there is PartPose.offset(0, -0, 0) == ZERO)
    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("head",
                CubeListBuilder.create().texOffs(32, 4).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 32);
    }
}
