package com.temog.contraband.content.roadsign;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;

/** C4: bootstrap for the road-sign locator-thread and search-limit tweaks. */
public final class RoadSignTweaksFeature {
    private RoadSignTweaksFeature() {}

    public static void init(IEventBus modBus) {
        MinecraftForge.EVENT_BUS.addListener(RoadSignLocator::onServerStopping);
    }
}
