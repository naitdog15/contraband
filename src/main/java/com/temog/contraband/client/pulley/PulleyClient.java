// D5: client bootstrap for the moving pulley block. No render-layer registration: the block model is
// minecraft:block/air (translation/D5.md s3a item 10). Called from ContrabandClient.init (HEAD pass).
package com.temog.contraband.client.pulley;

import com.temog.contraband.content.pulley.PulleyRegistry;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.IEventBus;

public final class PulleyClient {
    private PulleyClient() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(PulleyClient::registerRenderers);
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerBlockEntityRenderer(PulleyRegistry.MOVING_PULLEY_BLOCK_ENTITY.get(), MovingPulleyRenderer::new);
    }
}
