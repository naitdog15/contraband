// New (Contraband), adapted from Supplementaries 3.9.9 reg/ClientRegistry.java:130,159-161,443,560 (Moonlight's
// ModelLayerEvent / BlockEntityRendererEvent -> Forge EntityRenderersEvent on the mod bus).
package com.temog.contraband.client.pignata;

import com.temog.contraband.Contraband;
import com.temog.contraband.content.pignata.PignataRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.IEventBus;

/** E4 client bootstrap: model layer + block entity renderer. No render-layer registration for the block itself (it
 *  renders nothing through the chunk pipeline) and no item property (the item form goes through {@code PignataItem}). */
public final class PignataClient {
    private PignataClient() {}

    public static final ModelLayerLocation PIGNATA_LAYER = new ModelLayerLocation(Contraband.id("pignata"), "main");

    public static void init(IEventBus modBus) {
        modBus.addListener(PignataClient::onRegisterLayers);
        modBus.addListener(PignataClient::onRegisterRenderers);
    }

    private static void onRegisterLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(PIGNATA_LAYER, PignataBlockTileRenderer::createMesh);
    }

    private static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(PignataRegistry.PIGNATA_TILE.get(), PignataBlockTileRenderer::new);
    }
}
