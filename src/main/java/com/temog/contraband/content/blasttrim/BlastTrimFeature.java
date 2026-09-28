package com.temog.contraband.content.blasttrim;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.registry.ContrabandCreativeTabs;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Items;
import net.minecraftforge.eventbus.api.IEventBus;

public final class BlastTrimFeature {
    public static void init(IEventBus modBus) {
        BlastTrimRegistry.bootstrap();
        // Upstream: after the last #minecraft:trim_templates item in INGREDIENTS (ModCreativeTabs.java:155-157).
        // 1.20.1's last vanilla template there is SPIRE (CreativeModeTabs.java:1466).
        ContrabandCreativeTabs.addAfter(CreativeModeTabs.INGREDIENTS,
                () -> Items.SPIRE_ARMOR_TRIM_SMITHING_TEMPLATE,
                BlastTrimRegistry.BLAST_TRIM_TEMPLATE,
                ContrabandConfig.BlastTrim.ENABLED);
    }

    private BlastTrimFeature() {}
}
