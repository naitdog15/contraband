package com.temog.contraband.core.worldgen;

import net.minecraftforge.eventbus.api.IEventBus;

/**
 * C2 worldgen support entry point. No config category (it is {@code core/} infrastructure, gated by its
 * consumers, e.g. C1's {@code galleon.enabled}), no listeners: registration is the whole job.
 */
public final class CoreWorldgenFeature {
    private CoreWorldgenFeature() {}

    public static void init(IEventBus modBus) {
        CoreWorldgenRegistry.bootstrap();
    }
}
