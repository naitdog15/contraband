// D2: registers the server-thread step queue's listeners and gates the whole feature. No registry holder of its
// own (D5's PulleyRegistry holds the moving block) and no client init. translation/D2.md s3a.
package com.temog.contraband.content.pulley;

import com.temog.contraband.config.ContrabandConfig;
import net.mehvahdjukaar.supplementaries.configs.CommonConfigs;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;

public final class ContinuousPulleysFeature {
    private ContinuousPulleysFeature() {}

    public static void init(IEventBus modBus) {
        MinecraftForge.EVENT_BUS.addListener(PulleyStepQueue::onLevelTick);
        MinecraftForge.EVENT_BUS.addListener(PulleyStepQueue::onLevelUnload);
    }

    /** Contraband toggle AND Supplementaries' pulley feature flag; read at use time (CONVENTIONS s6). */
    public static boolean isActive() {
        return ContrabandConfig.ContinuousPulleys.ENABLED.get() && CommonConfigs.Redstone.PULLEY_ENABLED.get();
    }
}
