// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/worldgen/GalleonStructure.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.galleon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.mehvahdjukaar.moonlight.api.misc.StrOpt;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;

import java.util.Optional;

public class GalleonStructure extends Structure {

    // Upstream literals, H GalleonStructure.java:150,157.
    private static final int MAX_DEPTH = 10;
    private static final int MAX_DISTANCE_FROM_CENTER = 64;

    public static final Codec<GalleonStructure> CODEC = RecordCodecBuilder.<GalleonStructure>mapCodec(i -> i.group(
            settingsCodec(i),
            StructureTemplatePool.CODEC.fieldOf("start_pool").forGetter(s -> s.startPool),
            StrOpt.of(ResourceLocation.CODEC, "start_jigsaw_name").forGetter(s -> s.startJigsawName),
            StrOpt.of(Codec.INT, "y_offset", 0).forGetter(s -> s.yOffset),
            StrOpt.of(Climate.ParameterPoint.CODEC, "biome_point").forGetter(s -> s.biomePoint),
            StrOpt.of(Codec.BOOL, "require_sea_level", true).forGetter(s -> s.requireSeaLevel)
    ).apply(i, GalleonStructure::new)).codec();

    private final Holder<StructureTemplatePool> startPool;
    private final Optional<ResourceLocation> startJigsawName;
    private final int yOffset;
    private final Optional<Climate.ParameterPoint> biomePoint;
    private final boolean requireSeaLevel;

    public GalleonStructure(StructureSettings settings, Holder<StructureTemplatePool> startPool,
                            Optional<ResourceLocation> startJigsawName, int yOffset,
                            Optional<Climate.ParameterPoint> biomePoint, boolean requireSeaLevel) {
        super(settings);
        this.startPool = startPool;
        this.startJigsawName = startJigsawName;
        this.yOffset = yOffset;
        this.biomePoint = biomePoint;
        this.requireSeaLevel = requireSeaLevel;
    }

    @Override
    public StructureType<?> type() {
        return GalleonRegistry.GALLEON.get();
    }

    @Override
    public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        // Config gate first: also makes /locate and StructureCheck.canCreateStructure cheap when off
        // (MC/.../levelgen/structure/StructureCheck.java:91-93 calls findValidGenerationPoint).
        if (!GalleonFeature.enabled()) return Optional.empty();
        Optional<BlockPos> pos = getSuitablePosition(context);
        if (pos.isEmpty()) return Optional.empty();
        return JigsawPlacement.addPieces(context, this.startPool, this.startJigsawName, MAX_DEPTH, pos.get(),
                false, Optional.empty(), MAX_DISTANCE_FROM_CENTER);
    }

    private Optional<BlockPos> getSuitablePosition(GenerationContext context) {
        ChunkPos chunkPos = context.chunkPos();
        ChunkGenerator generator = context.chunkGenerator();
        LevelHeightAccessor heightAccessor = context.heightAccessor();
        RandomState randomState = context.randomState();
        int x = chunkPos.getMiddleBlockX();
        int z = chunkPos.getMiddleBlockZ();
        int y = generator.getFirstOccupiedHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, heightAccessor, randomState) + 1;
        if (this.requireSeaLevel && y != generator.getSeaLevel()) return Optional.empty();
        Climate.TargetPoint point = randomState.sampler().sample(QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z));
        if (this.biomePoint.isPresent() && !containsPoint(this.biomePoint.get(), point)) return Optional.empty();
        return Optional.of(new BlockPos(x, y + this.yOffset, z));
    }

    private static boolean containsPoint(Climate.ParameterPoint cube, Climate.TargetPoint p) {
        return cube.continentalness().min() <= p.continentalness() && cube.continentalness().max() >= p.continentalness()
                && cube.erosion().min() <= p.erosion() && cube.erosion().max() >= p.erosion()
                && cube.temperature().min() <= p.temperature() && cube.temperature().max() >= p.temperature()
                && cube.humidity().min() <= p.humidity() && cube.humidity().max() >= p.humidity()
                && cube.weirdness().min() <= p.weirdness() && cube.weirdness().max() >= p.weirdness()
                && cube.depth().min() <= p.depth() && cube.depth().max() >= p.depth();
    }

    public static final class Type implements StructureType<GalleonStructure> {
        @Override
        public Codec<GalleonStructure> codec() {
            return CODEC;
        }
    }
}
