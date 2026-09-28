package com.temog.contraband.content.galleon;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.plunderer.PlundererFeature;
import net.minecraftforge.eventbus.api.IEventBus;

public final class GalleonFeature {
    private GalleonFeature() {}

    public static void init(IEventBus modBus) {
        GalleonRegistry.init();   // class-load the holder before RegisterEvent (CONVENTIONS s4 item 3)
    }

    /**
     * Read at generation time (worldgen threads, /locate); never cached. Upstream nests the toggle under
     * [plunderer] (H configs/CommonConfigs.java:881-884), so the crew toggle also switches ships off.
     */
    public static boolean enabled() {
        return ContrabandConfig.Galleon.ENABLED.get() && PlundererFeature.enabled();
    }
}
