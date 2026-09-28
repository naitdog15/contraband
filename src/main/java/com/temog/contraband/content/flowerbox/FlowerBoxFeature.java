package com.temog.contraband.content.flowerbox;

import com.temog.contraband.config.ContrabandConfig;
import net.mehvahdjukaar.supplementaries.configs.CommonConfigs;
import net.minecraftforge.eventbus.api.IEventBus;

/** F2.2 flower boxes on any block: one Supplementaries mixin (FlowerBoxBlockMixin), nothing to register. */
public final class FlowerBoxFeature {
    private FlowerBoxFeature() {}

    /** Nothing to register or subscribe: the behaviour is one Supplementaries mixin. */
    public static void init(IEventBus modBus) {
    }

    /**
     * Read at use time (CONVENTIONS s6), AND-gated with Supplementaries' building.flower_box.enabled. Both COMMON configs
     * are synced on login, so the client's placement prediction (BlockItem.canPlace) agrees with the server.
     */
    public static boolean isActive() {
        return ContrabandConfig.FlowerBox.ENABLED.get() && CommonConfigs.Building.FLOWER_BOX_ENABLED.get();
    }
}
