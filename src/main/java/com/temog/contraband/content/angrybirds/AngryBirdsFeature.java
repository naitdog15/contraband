package com.temog.contraband.content.angrybirds;

import com.temog.contraband.config.ContrabandConfig;
import net.mehvahdjukaar.supplementaries.configs.CommonConfigs;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;

/**
 * F1.2 Angry Birds (Supplementaries 3.9.9): releasing a charged slingshot with a parrot on a shoulder flings the
 * parrot instead of the ammo and grants the hidden advancement contraband:husbandry/angry_birds (ParrotToss).
 * Nothing is registered.
 */
public final class AngryBirdsFeature {
    private AngryBirdsFeature() {}

    public static void init(IEventBus modBus) {
        // LOWEST, close to upstream's toss inside releaseUsing: higher-priority listeners run first; their cancel wins.
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, ParrotToss::onUseItemStop);
    }

    /**
     * Read at use time (CONVENTIONS s6). Both flags are COMMON configs synced to clients, so the client's cancel is a
     * prediction that normally matches; the server's answer is the one that counts.
     */
    public static boolean isActive() {
        return ContrabandConfig.AngryBirds.ENABLED.get() && CommonConfigs.Tools.SLINGSHOT_ENABLED.get();
    }
}
