package com.temog.contraband.client.bubbleblower;

import com.temog.contraband.content.bubbleblower.BubbleBlowerRegistry;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.eventbus.api.IEventBus;

/** F1.5 client: the provider for the contraband:suds_emitter meta particle. */
public final class BubbleBlowerClient {
    private BubbleBlowerClient() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(BubbleBlowerClient::registerParticles);
    }

    /** registerSpecial: the emitter renders nothing, so it has no sprites and no particle JSON. */
    private static void registerParticles(RegisterParticleProvidersEvent event) {
        event.registerSpecial(BubbleBlowerRegistry.SUDS_EMITTER.get(), new SudsEmitterParticle.Factory());
    }
}
