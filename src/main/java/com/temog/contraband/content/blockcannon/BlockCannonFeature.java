package com.temog.contraband.content.blockcannon;

import com.temog.contraband.config.ContrabandConfig;
import net.mehvahdjukaar.supplementaries.configs.CommonConfigs;
import net.minecraftforge.eventbus.api.IEventBus;

public final class BlockCannonFeature {
    private BlockCannonFeature() {}

    public static void init(IEventBus modBus) {}

    /** AND-gate with Supplementaries' cannon flag (CONVENTIONS s6); read at use time only. */
    public static boolean fixesActive() {
        return ContrabandConfig.BlockCannon.ENABLED.get() && CommonConfigs.Functional.CANNON_ENABLED.get();
    }
}
