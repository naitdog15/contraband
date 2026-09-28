package com.temog.contraband.content.confetti;

import com.temog.contraband.config.ContrabandConfig;
import net.mehvahdjukaar.moonlight.api.item.additional_placements.AdditionalItemPlacementsAPI;
import net.mehvahdjukaar.supplementaries.configs.CommonConfigs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;

/**
 * E3 bootstrap. HEAD-created shared type: {@link #isActive()} is read by every other E3 class, on both lanes.
 * The litter placement is registered unconditionally and gated in {@code overrideUseOn}, and the right-click hook
 * is gated inside itself, so toggling either config works without a restart (T9).
 */
public final class ConfettiFeature {
    private ConfettiFeature() {}

    public static void init(IEventBus modBus) {
        ConfettiRegistry.load();
        // CONVENTIONS s4: called from the mod constructor (Moonlight asserts the init phase). Listeners run after
        // all items exist, and again during registry sync on world load, where popper() serves its cached item.
        AdditionalItemPlacementsAPI.addRegistration(event -> {
            Item popper = ConfettiRegistry.popper();
            if (popper == null || popper == Items.AIR) return; // Moonlight throws AssertionError on AIR
            event.register(popper, new ConfettiLitterPlacement(ConfettiRegistry.CONFETTI_LITTER.get()));
        });
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, ConfettiPopperUse::onRightClickItem);
    }

    /** T9. Read at use time only, never cached in a static initialiser (CONVENTIONS s6). */
    public static boolean isActive() {
        return ContrabandConfig.Confetti.ENABLED.get() && CommonConfigs.Tools.POPPER_ENABLED.get();
    }
}
