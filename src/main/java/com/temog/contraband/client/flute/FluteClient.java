// F1.7 s3.4. Client bootstrap: registers the flute multi-pet tooltip on the Forge event bus.
package com.temog.contraband.client.flute;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;

/** HEAD-PLAN sonnet_lane, F1.7 s3.4. Server never fires {@code ItemTooltipEvent}, so this stays client-only. */
public final class FluteClient {
    private FluteClient() {}

    public static void init(IEventBus modBus) {
        // addListener(Consumer) defaults to EventPriority.NORMAL, receiveCanceled=false.
        MinecraftForge.EVENT_BUS.addListener(FluteTooltip::onTooltip);
    }
}
