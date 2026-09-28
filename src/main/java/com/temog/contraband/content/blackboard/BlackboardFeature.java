package com.temog.contraband.content.blackboard;

import com.temog.contraband.config.ContrabandConfig;
import net.mehvahdjukaar.supplementaries.configs.CommonConfigs;
import net.minecraftforge.eventbus.api.IEventBus;

/**
 * F2.4 blackboard sounds: two sound events (BlackboardRegistry) played by two Supplementaries mixins
 * (BlackboardBlockMixin for drawing directly, BlackboardBlockTileMixin for a drawing saved from the screen).
 */
public final class BlackboardFeature {
    private BlackboardFeature() {}

    /** Nothing to subscribe: the behaviour is two Supplementaries mixins. */
    public static void init(IEventBus modBus) {
        BlackboardRegistry.bootstrap();
    }

    /**
     * Read at use time on the server thread (CONVENTIONS s6), AND-gated with Supplementaries' building.blackboard.enabled.
     * Never call it from a static initialiser: Supplementaries' CommonConfigs throws before its spec loads.
     */
    public static boolean isActive() {
        return ContrabandConfig.Blackboard.ENABLED.get() && CommonConfigs.Building.BLACKBOARD_ENABLED.get();
    }
}
