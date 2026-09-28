// E9: bootstrap; Moonlight placement for supplementaries:bunting (mirrors H/reg/RegUtils.java:56-99 pattern)
package com.temog.contraband.content.bunting;

import com.temog.contraband.config.ContrabandConfig;
import net.mehvahdjukaar.moonlight.api.item.additional_placements.AdditionalItemPlacementsAPI;
import net.mehvahdjukaar.supplementaries.configs.CommonConfigs;
import net.mehvahdjukaar.supplementaries.reg.ModRegistry;
import net.minecraftforge.eventbus.api.IEventBus;

public final class BuntingFeature {
    private BuntingFeature() {}

    /** Called from the Contraband constructor (Moonlight asserts the init phase, Moonlight.java:220-227). */
    public static void init(IEventBus modBus) {
        BuntingRegistry.load();
        // Listeners run after item registration (Moonlight.java:102-103) and again when the block-to-item map is
        // rebuilt (AdditionalItemPlacementsAPI.java:122-130), so build a new BuntingPlacement instance each time.
        AdditionalItemPlacementsAPI.addRegistration(event ->
                event.register(ModRegistry.BUNTING.get(), new BuntingPlacement()));
    }

    /** CONVENTIONS s6 AND-gate; read at use time (both specs are synced: src120/configs/CommonConfigs.java:64, ContrabandConfig setSynced). */
    public static boolean enabled() {
        return ContrabandConfig.Bunting.ENABLED.get() && CommonConfigs.Building.BUNTINGS_ENABLED.get();
    }
}
