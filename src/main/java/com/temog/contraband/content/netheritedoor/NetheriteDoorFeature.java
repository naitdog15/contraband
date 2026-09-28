package com.temog.contraband.content.netheritedoor;

import com.temog.contraband.config.ContrabandConfig;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;

/** F1.8a: locked netherite doors and trapdoors resist players without the key (NetheriteDoorProtection). */
public final class NetheriteDoorFeature {
    private NetheriteDoorFeature() {}

    public static void init(IEventBus modBus) {
        // HIGH: cancel before NORMAL listeners (area-mining tools, break loggers) act on the break.
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGH, NetheriteDoorProtection::onBreak);
    }

    /**
     * Read at use time (CONVENTIONS s6). Opt-in, default false. Not AND-gated with Supplementaries' netherite door
     * flags: placed doors keep working as locks when those are off.
     */
    public static boolean isActive() {
        return ContrabandConfig.NetheriteDoors.UNBREAKABLE.get();
    }
}
