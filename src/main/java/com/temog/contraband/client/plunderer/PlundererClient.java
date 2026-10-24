// A1 translation spec s3 item 6.
package com.temog.contraband.client.plunderer;

import com.temog.contraband.Contraband;
import com.temog.contraband.client.plunderer.rifle.RifleClient;
import com.temog.contraband.content.plunderer.PlundererRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.IEventBus;

public final class PlundererClient {
    private PlundererClient() {}
    public static final ModelLayerLocation PLUNDERER_LAYER = new ModelLayerLocation(Contraband.id("plunderer"), "main");

    public static void init(IEventBus modBus) {
        modBus.addListener(PlundererClient::onRegisterRenderers);
        modBus.addListener(PlundererClient::onRegisterLayers);
        RifleClient.init(modBus);   // plunderer-v2 rifle: hand model hooks, scope, particles
    }

    private static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(PlundererRegistry.PLUNDERER.get(), PlundererRenderer::new);
    }

    private static void onRegisterLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(PLUNDERER_LAYER, PlundererModel::createMesh);
    }
}
