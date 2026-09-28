package com.temog.contraband.content.pulley;

import com.temog.contraband.content.pulley.dev.PulleyDevCommand;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;

public final class PulleyFeature {
    private PulleyFeature() {}

    public static void init(IEventBus modBus) {
        PulleyRegistry.init();
        if (PulleyDevCommand.ENABLED) {
            MinecraftForge.EVENT_BUS.addListener(PulleyDevCommand::onRegisterCommands);
        }
    }
}
