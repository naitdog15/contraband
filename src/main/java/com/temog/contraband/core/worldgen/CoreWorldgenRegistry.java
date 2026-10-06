package com.temog.contraband.core.worldgen;

import com.temog.contraband.registry.ContrabandRegistries;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElementType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraftforge.registries.RegistryObject;

/**
 * C2 worldgen support: the six {@code contraband:} worldgen types the Galleon (C1) consumes.
 * Shared registration point (docs/translation/C2.md s3.1) so every ported/new worldgen class can reference its
 * own {@code getType()}/{@code type()} back to a holder that exists before any of them compile.
 */
public final class CoreWorldgenRegistry {
    private CoreWorldgenRegistry() {}

    /** Concrete-class field type, not {@code Feature<Config>}: {@code DeferredRegister.register}'s type parameter is
     *  inferred from the constructor reference (RegistryObject is invariant), matching the BarnaclesRegistry precedent. */
    public static final RegistryObject<SpawnEntityWithPassengersFeature> SPAWN_ENTITY_WITH_PASSENGERS =
            ContrabandRegistries.FEATURES.register("spawn_entity_with_passengers", SpawnEntityWithPassengersFeature::new);

    public static final RegistryObject<StructurePlacementType<RandomSpreadStructurePlacementWithExclusion>> RANDOM_SPREAD_WITH_EXCLUSION =
            ContrabandRegistries.STRUCTURE_PLACEMENTS.register("random_spread_with_exclusion",
                    () -> () -> RandomSpreadStructurePlacementWithExclusion.CODEC);

    public static final RegistryObject<StructurePoolElementType<DrySinglePoolElement>> DRY_SINGLE_POOL_ELEMENT =
            ContrabandRegistries.STRUCTURE_POOL_ELEMENTS.register("dry_single_pool_element",
                    () -> () -> DrySinglePoolElement.CODEC);

    public static final RegistryObject<StructureProcessorType<RemoveDisabledBlocksProcessor>> REMOVE_DISABLED_BLOCKS =
            ContrabandRegistries.STRUCTURE_PROCESSORS.register("remove_disabled_blocks",
                    () -> () -> RemoveDisabledBlocksProcessor.CODEC);
    public static final RegistryObject<StructureProcessorType<GoldBarsUpgradeProcessor>> GOLD_BARS_UPGRADE =
            ContrabandRegistries.STRUCTURE_PROCESSORS.register("gold_bars_upgrade",
                    () -> () -> GoldBarsUpgradeProcessor.CODEC);
    public static final RegistryObject<StructureProcessorType<CannonRotationProcessor>> CANNON_ROTATION =
            ContrabandRegistries.STRUCTURE_PROCESSORS.register("cannon_rotation",
                    () -> () -> CannonRotationProcessor.CODEC);
    /** W4: vanilla bells in rotated/mirrored templates (the galleon mast bell); BellBlock does not rotate itself. */
    public static final RegistryObject<StructureProcessorType<BellRotationProcessor>> BELL_ROTATION =
            ContrabandRegistries.STRUCTURE_PROCESSORS.register("bell_rotation",
                    () -> () -> BellRotationProcessor.CODEC);

    /** Force class-load from {@link CoreWorldgenFeature#init}; the static fields above must run before RegisterEvent.
     *  Named to match the F1.5 registry-bootstrap precedent (CONVENTIONS s4 item 3). */
    static void bootstrap() {}
}
