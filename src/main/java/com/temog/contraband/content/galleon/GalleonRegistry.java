package com.temog.contraband.content.galleon;

import com.temog.contraband.registry.ContrabandRegistries;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraftforge.registries.RegistryObject;

public final class GalleonRegistry {
    private GalleonRegistry() {}

    // Mirrors H reg/ModWorldgen.java:30-31. Registered unconditionally (CONVENTIONS s4, H5).
    public static final RegistryObject<StructureType<GalleonStructure>> GALLEON =
            ContrabandRegistries.STRUCTURE_TYPES.register("galleon", GalleonStructure.Type::new);

    static void init() {}
}
