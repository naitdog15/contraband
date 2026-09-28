// Ported from Supplementaries 1.21-3.9.9 net/mehvahdjukaar/supplementaries/reg/ModRegistry.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.blasttrim;

import com.temog.contraband.Contraband;
import com.temog.contraband.registry.ContrabandRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.SmithingTemplateItem;
import net.minecraft.world.item.armortrim.TrimPattern;
import net.minecraftforge.registries.RegistryObject;

public final class BlastTrimRegistry {
    /** Datapack registry key; the JSON is data/contraband/trim_pattern/blast.json. */
    public static final ResourceKey<TrimPattern> BLAST_TRIM =
            ResourceKey.create(Registries.TRIM_PATTERN, Contraband.id("blast"));

    public static final RegistryObject<SmithingTemplateItem> BLAST_TRIM_TEMPLATE =
            ContrabandRegistries.ITEMS.register("blast_armor_trim_smithing_template",
                    () -> SmithingTemplateItem.createArmorTrimTemplate(BLAST_TRIM));

    static void bootstrap() { /* forces class init before RegisterEvent (CONVENTIONS s4.3) */ }

    private BlastTrimRegistry() {}
}
