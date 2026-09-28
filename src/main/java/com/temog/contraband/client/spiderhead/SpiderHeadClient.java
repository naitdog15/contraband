package com.temog.contraband.client.spiderhead;

import com.temog.contraband.Contraband;
import com.temog.contraband.content.spiderhead.SpiderSkullBlock;
import com.temog.contraband.content.spiderhead.SpiderHeadRegistry;
import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.PiglinRenderer;
import net.minecraft.client.renderer.entity.ArmorStandRenderer;
import net.minecraft.client.renderer.entity.IllagerRenderer;
import net.minecraft.client.renderer.entity.VillagerRenderer;
import net.minecraft.client.renderer.entity.WanderingTraderRenderer;
import net.minecraft.client.model.SkullModel;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.ForgeRegistries;

public final class SpiderHeadClient {
    private SpiderHeadClient() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(SpiderHeadClient::onLayerDefinitions);
        modBus.addListener(SpiderHeadClient::onRegisterRenderers);
        modBus.addListener(SpiderHeadClient::onCreateSkullModels);
        modBus.addListener(SpiderHeadClient::onAddLayers);
    }

    private static void onLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions e) {
        e.registerLayerDefinition(SpiderHeadModels.LAYER, SpiderHeadModels::createLayer);
    }

    private static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerBlockEntityRenderer(SpiderHeadRegistry.SPIDER_HEAD_TILE.get(), SpiderSkullBlockTileRenderer::new);
    }

    private static void onCreateSkullModels(EntityRenderersEvent.CreateSkullModels e) {
        e.registerSkullModel(SpiderSkullBlock.TYPE, new SkullModel(e.getEntityModelSet().bakeLayer(SpiderHeadModels.LAYER)));
        // Read once at client startup (this event fires once); config-diff LEAD-DECISIONS #4. Same cadence
        // Supplementaries' own toggle effectively has, since its dynamic resource pack is also (re)generated at
        // startup/resource-reload, not read live every frame.
        SkullBlockRenderer.SKIN_BY_TYPE.put(SpiderSkullBlock.TYPE, SpiderHeadModels.texture());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void onAddLayers(EntityRenderersEvent.AddLayers e) {
        EntityModelSet models = e.getEntityModels();
        for (String skin : e.getSkins()) {
            EntityRenderer<?> r = e.getPlayerSkin(skin);
            if (r instanceof LivingEntityRenderer ler && ler.getModel() instanceof HeadedModel)
                ler.addLayer(new SpiderHeadEyesLayer(ler, models, 1.0F, 1.0F, 1.0F));
        }
        for (EntityType<?> type : ForgeRegistries.ENTITY_TYPES) {
            try {
                EntityRenderer<?> r = e.getEntityRenderer(type);
                if (!(r instanceof LivingEntityRenderer ler) || !(ler.getModel() instanceof HeadedModel) || !hasVanillaHeadLayer(r)) continue;
                boolean piglin = r instanceof PiglinRenderer;
                float sxz = piglin ? 1.0019531F : 1.0F;
                ler.addLayer(new SpiderHeadEyesLayer(ler, models, sxz, 1.0F, sxz));
            } catch (Exception ex) {
                Contraband.LOGGER.warn("[Contraband] Could not add spider head eyes layer to {}", type, ex);
            }
        }
    }

    /** Renderers that add a vanilla CustomHeadLayer in their constructor. */
    private static boolean hasVanillaHeadLayer(EntityRenderer<?> r) {
        return r instanceof HumanoidMobRenderer || r instanceof IllagerRenderer || r instanceof VillagerRenderer
                || r instanceof WanderingTraderRenderer || r instanceof ArmorStandRenderer;
    }
}
