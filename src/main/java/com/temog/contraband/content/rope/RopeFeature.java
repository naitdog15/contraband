package com.temog.contraband.content.rope;

import com.temog.contraband.config.ContrabandConfig;
import net.minecraftforge.eventbus.api.IEventBus;

/** D1 rope tweaks: the #1915 walk-down (RopeItemMixin, RopeWalkDown) and the un_movable_by_ropes alias tag. */
public final class RopeFeature {
    private RopeFeature() {}

    /** Nothing to register or subscribe: the behaviour is one Supplementaries mixin and a data tag. */
    public static void init(IEventBus modBus) {
    }

    /** Read at use time (CONVENTIONS s6). The COMMON config is Moonlight-synced on login, so client and server agree. */
    public static boolean isActive() {
        return ContrabandConfig.RopeTweaks.ENABLED.get();
    }
}
