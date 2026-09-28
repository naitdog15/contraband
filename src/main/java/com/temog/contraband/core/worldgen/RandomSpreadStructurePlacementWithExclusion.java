// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/worldgen/RandomSpreadStructurePlacementWithExclusion.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.core.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.mehvahdjukaar.moonlight.api.misc.StrOpt;
import net.minecraft.core.Vec3i;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;

import java.util.List;
import java.util.Optional;

@SuppressWarnings("deprecation") // StructurePlacement.ExclusionZone is @Deprecated in 1.20.1
public class RandomSpreadStructurePlacementWithExclusion extends RandomSpreadStructurePlacement {

    public static final Codec<RandomSpreadStructurePlacementWithExclusion> CODEC = ExtraCodecs.validate(
            RecordCodecBuilder.<RandomSpreadStructurePlacementWithExclusion>mapCodec(i -> i.group(
                    StrOpt.of(Vec3i.offsetCodec(16), "locate_offset", Vec3i.ZERO).forGetter(p -> p.locateOffset()),
                    StrOpt.of(FrequencyReductionMethod.CODEC, "frequency_reduction_method", FrequencyReductionMethod.DEFAULT).forGetter(p -> p.frequencyReductionMethod()),
                    StrOpt.of(Codec.floatRange(0.0F, 1.0F), "frequency", 1.0F).forGetter(p -> p.frequency()),
                    ExtraCodecs.NON_NEGATIVE_INT.fieldOf("salt").forGetter(p -> p.salt()),
                    StrOpt.of(StructurePlacement.ExclusionZone.CODEC.listOf(), "exclusion_zones", List.of()).forGetter(RandomSpreadStructurePlacementWithExclusion::exclusionZones),
                    Codec.intRange(0, 4096).fieldOf("spacing").forGetter(RandomSpreadStructurePlacement::spacing),
                    Codec.intRange(0, 4096).fieldOf("separation").forGetter(RandomSpreadStructurePlacement::separation),
                    StrOpt.of(RandomSpreadType.CODEC, "spread_type", RandomSpreadType.LINEAR).forGetter(RandomSpreadStructurePlacement::spreadType)
            ).apply(i, RandomSpreadStructurePlacementWithExclusion::new)),
            RandomSpreadStructurePlacementWithExclusion::validate).codec();

    private final List<StructurePlacement.ExclusionZone> exclusionZones;

    public RandomSpreadStructurePlacementWithExclusion(Vec3i locateOffset, FrequencyReductionMethod method, float frequency,
            int salt, List<StructurePlacement.ExclusionZone> exclusionZones, int spacing, int separation, RandomSpreadType spreadType) {
        super(locateOffset, method, frequency, salt, Optional.empty(), spacing, separation, spreadType);
        this.exclusionZones = List.copyOf(exclusionZones);
    }

    private static DataResult<RandomSpreadStructurePlacementWithExclusion> validate(RandomSpreadStructurePlacementWithExclusion p) {
        return p.spacing() <= p.separation() ? DataResult.error(() -> "Spacing has to be larger than separation") : DataResult.success(p);
    }

    /** 1.21 applyInteractionsWithOtherStructures does not exist; StructurePlacement.java:62-70. */
    @Override
    public boolean isStructureChunk(ChunkGeneratorStructureState state, int chunkX, int chunkZ) {
        if (!super.isStructureChunk(state, chunkX, chunkZ)) return false;
        for (StructurePlacement.ExclusionZone zone : exclusionZones) {
            if (state.hasStructureChunkInRange(zone.otherSet(), chunkX, chunkZ, zone.chunkCount())) return false;
        }
        return true;
    }

    @Override
    public StructurePlacementType<?> type() { return CoreWorldgenRegistry.RANDOM_SPREAD_WITH_EXCLUSION.get(); }

    public List<StructurePlacement.ExclusionZone> exclusionZones() { return exclusionZones; }
}
