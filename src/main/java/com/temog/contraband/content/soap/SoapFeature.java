package com.temog.contraband.content.soap;

import com.temog.contraband.config.ContrabandConfig;
import net.mehvahdjukaar.supplementaries.configs.CommonConfigs;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;

/**
 * F1.4 soap on mobs: wither skeletons become skeletons, slimes take damage (SoapEntityInteractions).
 * F2.8 soap removes antique ink from written books and maps (two recipe types in SoapRegistry, gated by their recipe
 * conditions), and the suspicious-block guard (SusRecipeGuard, applied by mixin/supplementaries/SusRecipeMixin).
 */
public final class SoapFeature {
    private SoapFeature() {}

    public static void init(IEventBus modBus) {
        SoapRegistry.bootstrap();   // F2.8: queues the two recipe serializers before RegisterEvent
        // LOWEST: Supplementaries' LOW listener cleans slimed mobs first and cancels; cancelled events skip us.
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, SoapEntityInteractions::onEntityInteract);
    }

    /** Read at use time (CONVENTIONS s6). Both flags are COMMON and synced, so client prediction and server agree. */
    public static boolean isActive() {
        return ContrabandConfig.Soap.ENABLED.get() && CommonConfigs.Functional.SOAP_ENABLED.get();
    }
}
