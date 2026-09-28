// A2c feature bootstrap (docs/translation/A2c.md s3.3.2).
package com.temog.contraband.content.plunderer;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.core.cannon.CannonClaimManager;
import net.mehvahdjukaar.supplementaries.configs.CommonConfigs;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;

public final class PlundererCannonsFeature {
    private PlundererCannonsFeature() {}

    public static void init(IEventBus modBus) {
        PlundererCannonsRegistry.init();
        CannonClaimManager.init();
        MinecraftForge.EVENT_BUS.addListener(CannonPoiBackfill::onChunkLoad);
    }

    /** One gate for the goal and CannonBlockTileMixin; read at use time only (CONVENTIONS s6). */
    public static boolean isActive() {
        return ContrabandConfig.PlundererCannons.ENABLED.get()
                && ContrabandConfig.Plunderer.ENABLED.get()
                && CommonConfigs.Functional.CANNON_ENABLED.get();
    }
}
