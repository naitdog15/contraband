package com.temog.contraband.client.breezerod;

import com.temog.contraband.content.breezerod.BreezeRodRegistry;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.eventbus.api.IEventBus;

public final class BreezeRodClient {
    private BreezeRodClient() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(BreezeRodClient::onRegisterParticleProviders);
    }

    private static void onRegisterParticleProviders(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(BreezeRodRegistry.WIND_SWIRL.get(), WindSwirlParticle.Factory::new);
    }
}
