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

import java.util.List;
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
            StrOpt.of(Codec.BOOL, "require_sea_level", true).forGetter(s -> s.requireSeaLevel),
            // Contraband (pirate ships): optional hull facts for the Plunderlord code. Absent = the galleon's (galleon.json).
            StrOpt.of(ShipProfile.CODEC, "ship_profile").forGetter(s -> s.shipProfile)
    ).apply(i, GalleonStructure::new)).codec();

    private final Holder<StructureTemplatePool> startPool;
    private final Optional<ResourceLocation> startJigsawName;
    private final int yOffset;
    private final Optional<Climate.ParameterPoint> biomePoint;
    private final boolean requireSeaLevel;
    private final Optional<ShipProfile> shipProfile;

    public GalleonStructure(StructureSettings settings, Holder<StructureTemplatePool> startPool,
                            Optional<ResourceLocation> startJigsawName, int yOffset,
                            Optional<Climate.ParameterPoint> biomePoint, boolean requireSeaLevel,
                            Optional<ShipProfile> shipProfile) {
        super(settings);
        this.startPool = startPool;
        this.startJigsawName = startJigsawName;
        this.yOffset = yOffset;
        this.biomePoint = biomePoint;
        this.requireSeaLevel = requireSeaLevel;
        this.shipProfile = shipProfile;
    }

    @Override
    public StructureType<?> type() {
        return GalleonRegistry.GALLEON.get();
    }

    /** This structure's ship profile; {@link ShipProfile#GALLEON} when its JSON has no {@code ship_profile}. */
    public ShipProfile profile() {
        return this.shipProfile.orElse(ShipProfile.GALLEON);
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

    /**
     * Contraband (pirate ships). Hull facts the Plunderlord code needs, as template-local Y offsets above the start piece's
     * minY. {@code hullTop}: highest feet Y a Plunderlord may stand or teleport to (above it is rigging). {@code mainDeck}:
     * feet Y of the open main deck (stand-off and deck samplers). {@code captainDoor}: fixed cells of the quarters door;
     * when empty, the quarters are found by scanning the start piece for a gold door. {@code spawnDecks}: deck feet Ys the
     * ledger's last-resort spawn sampler tries; when empty, it samples every height from minY + 1 to the hull top.
     */
    public record ShipProfile(int hullTop, int mainDeck, Optional<CaptainDoor> captainDoor, List<Integer> spawnDecks) {
        public static final Codec<ShipProfile> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(1, 384).fieldOf("hull_top").forGetter(ShipProfile::hullTop),
                Codec.intRange(0, 384).fieldOf("main_deck").forGetter(ShipProfile::mainDeck),
                StrOpt.of(CaptainDoor.CODEC, "captain_door").forGetter(ShipProfile::captainDoor),
                StrOpt.of(Codec.intRange(0, 384).listOf(), "spawn_decks", List.of()).forGetter(ShipProfile::spawnDecks)
        ).apply(i, ShipProfile::new));

        /**
         * The galleon (galleon.nbt, 19x37x47; the values were hardcoded in CaptainShipBounds, CaptainQuarters and
         * CaptainShipLedger before the pirate ships, checked 2026-10-13): hull planks end at template y14 and the
         * rigging runs y23-31, so the hull top is 15; the main deck sits 7 below it. Gold door lower half (9,8,11),
         * facing north, powered by the deck-side sconce lever; first cell inside (9,8,10), deck cell outside (9,8,12),
         * and a seed (9,8,8) that is inside even with the door gone.
         */
        public static final ShipProfile GALLEON = new ShipProfile(15, 8,
                Optional.of(new CaptainDoor(new BlockPos(9, 8, 11), new BlockPos(9, 8, 10), new BlockPos(9, 8, 12),
                        new BlockPos(9, 8, 8))),
                List.of(13, 11, 9, 8, 6));

        public ShipProfile {
            spawnDecks = List.copyOf(spawnDecks);
        }
    }

    /** Template-local cells of a captain's quarters door: lower half, first cell inside, deck cell outside, inside seed. */
    public record CaptainDoor(BlockPos door, BlockPos inside, BlockPos outside, BlockPos seed) {
        public static final Codec<CaptainDoor> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("door").forGetter(CaptainDoor::door),
                BlockPos.CODEC.fieldOf("inside").forGetter(CaptainDoor::inside),
                BlockPos.CODEC.fieldOf("outside").forGetter(CaptainDoor::outside),
                BlockPos.CODEC.fieldOf("seed").forGetter(CaptainDoor::seed)
        ).apply(i, CaptainDoor::new));
    }
}
