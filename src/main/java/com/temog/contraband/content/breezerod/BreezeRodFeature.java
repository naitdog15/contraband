// (own class; placement wiring mirrors Supplementaries 3.1.43 reg/RegUtils.java:57-86 and 3.9.9 reg/RegUtils.java:70-73)
package com.temog.contraband.content.breezerod;

import com.temog.contraband.Contraband;
import com.temog.contraband.config.ContrabandConfig;
import net.mehvahdjukaar.moonlight.api.item.additional_placements.AdditionalItemPlacementsAPI;
import net.mehvahdjukaar.supplementaries.common.events.overrides.SuppAdditionalPlacement;
import net.mehvahdjukaar.supplementaries.configs.CommonConfigs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraftforge.eventbus.api.IEventBus;

public final class BreezeRodFeature {
    private BreezeRodFeature() {}

    /** Called from the Contraband constructor (Moonlight asserts the init phase, Moonlight.java:220-227). */
    public static void init(IEventBus modBus) {
        BreezeRodRegistry.touch();
        if (BreezeRodRegistry.BREEZE_ROD_BLOCK == null) {
            Contraband.LOGGER.info("[Contraband] ntrials is not loaded: Breeze Rod block not registered (E6a)");
            return;
        }
        AdditionalItemPlacementsAPI.addRegistration(BreezeRodFeature::registerPlacement);
    }

    /**
     * Runs inside Moonlight's afterItemReg (BLOCK_ENTITY_TYPE registration, after every mod's items) and again when
     * registry maps are rebuilt on sync (AdditionalItemPlacementsAPI.java:122-130). Configs are read here, never in a
     * static initialiser (CONVENTIONS s6). Both Supp and Contraband load their COMMON spec in their constructors.
     */
    private static void registerPlacement(AdditionalItemPlacementsAPI.Event event) {
        if (!ContrabandConfig.BreezeRod.ENABLED.get()) return;
        if (!CommonConfigs.Tweaks.PLACEABLE_RODS.get()) return;
        Item rod = BreezeRodRegistry.ntrialsBreezeRod();
        if (rod == null || rod == Items.AIR) { // Moonlight throws AssertionError on AIR (:109-115)
            Contraband.LOGGER.warn("[Contraband] ntrials is loaded but {} is not registered; breeze rods stay unplaceable",
                    BreezeRodRegistry.NTRIALS_BREEZE_ROD);
            return;
        }
        event.register(rod, new SuppAdditionalPlacement(BreezeRodRegistry.BREEZE_ROD_BLOCK.get()));
    }
}
