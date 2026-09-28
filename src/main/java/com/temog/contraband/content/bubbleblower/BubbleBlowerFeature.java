package com.temog.contraband.content.bubbleblower;

import com.temog.contraband.config.ContrabandConfig;
import net.mehvahdjukaar.moonlight.api.platform.RegHelper;
import net.mehvahdjukaar.moonlight.api.util.DispenserHelper;
import net.mehvahdjukaar.supplementaries.configs.CommonConfigs;
import net.mehvahdjukaar.supplementaries.reg.ModRegistry;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

/** F1.5 bubble blowers in dispensers: a Moonlight dynamic dispenser behaviour (BubbleBlowerBehavior) and its suds emitter particle. */
public final class BubbleBlowerFeature {
    private BubbleBlowerFeature() {}

    public static void init(IEventBus modBus) {
        BubbleBlowerRegistry.bootstrap();
        modBus.addListener(BubbleBlowerFeature::onCommonSetup);
    }

    /**
     * Read at use time (CONVENTIONS s6), AND-gated with Supplementaries' general.dispensers and tools.bubble_blower.enabled,
     * which upstream also checks when it registers the behaviour.
     */
    public static boolean isActive() {
        return ContrabandConfig.BubbleBlowerDispenser.ENABLED.get()
                && CommonConfigs.General.DISPENSERS.get()
                && CommonConfigs.Tools.BUBBLE_BLOWER_ENABLED.get();
    }

    private static void onCommonSetup(FMLCommonSetupEvent event) {
        // main thread: Moonlight keeps its dispenser listeners in plain ArrayLists and setup is dispatched in parallel
        event.enqueueWork(() -> RegHelper.addDynamicDispenserBehaviorRegistration(BubbleBlowerFeature::registerDispenserBehaviors));
    }

    /** Moonlight runs this on every data reload; a new behaviour each time, so it wraps the current map entry. */
    private static void registerDispenserBehaviors(DispenserHelper.Event event) {
        // upstream's registration gates (3.9.9 DispenserBehaviorsManager)
        if (!CommonConfigs.General.DISPENSERS.get() || !CommonConfigs.Tools.BUBBLE_BLOWER_ENABLED.get()) return;
        event.register(new BubbleBlowerBehavior(ModRegistry.BUBBLE_BLOWER.get()));
    }
}
