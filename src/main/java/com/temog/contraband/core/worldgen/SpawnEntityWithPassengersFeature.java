// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/worldgen/SpawnEntityWithPassengersFeature.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.core.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.mehvahdjukaar.moonlight.api.misc.StrOpt;
import net.mehvahdjukaar.moonlight.api.set.wood.WoodType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.AlwaysTrueTest;
import net.minecraft.world.level.levelgen.structure.templatesystem.RuleTest;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.event.ForgeEventFactory;

import com.temog.contraband.content.cannonboat.CannonBoatEntity;
import com.temog.contraband.Contraband;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.PlundererVariant;
import net.mehvahdjukaar.supplementaries.reg.ModRegistry;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class SpawnEntityWithPassengersFeature extends Feature<SpawnEntityWithPassengersFeature.Config> {

    private static final Set<String> WARNED_VARIANTS = ConcurrentHashMap.newKeySet();

    public SpawnEntityWithPassengersFeature() { super(Config.CODEC); }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        Config config = ctx.config();
        WorldGenLevel level = ctx.level();
        BlockPos origin = ctx.origin();
        RandomSource random = ctx.random();
        for (int i = 0; i < config.attempts() + 5; i++) {                       // upstream :96
            BlockPos spawnPos = origin.offset(random.nextIntBetweenInclusive(-config.spread(), config.spread()), 0,
                                              random.nextIntBetweenInclusive(-config.spread(), config.spread()));
            if (!isWritable(level, spawnPos)) continue;                          // before any read: region bounds
            if (config.projection() == StructureTemplatePool.Projection.TERRAIN_MATCHING) {
                spawnPos = spawnPos.atY(level.getHeight(Heightmap.Types.WORLD_SURFACE_WG,
                        spawnPos.getX(), spawnPos.getZ()));                      // fix: upstream :102 sampled origin
            }
            if (!level.isEmptyBlock(spawnPos)) continue;
            if (!config.groundRule().test(level.getBlockState(spawnPos.below()), random)) continue;
            if (trySpawningAt(config, level, spawnPos, random)) return true;
        }
        return false;
    }

    /** Worldgen: only the chunk being generated (vanilla clips structure entities the same way,
     *  StructureTemplate.java:415-417). /place on a ServerLevel: loaded chunks only, never loads one. */
    static boolean isWritable(WorldGenLevel level, BlockPos pos) {
        if (level instanceof WorldGenRegion region) {
            ChunkPos c = region.getCenter();
            return SectionPos.blockToSectionCoord(pos.getX()) == c.x && SectionPos.blockToSectionCoord(pos.getZ()) == c.z;
        }
        return level.hasChunkAt(pos);
    }

    @SuppressWarnings("deprecation") // WorldGenRegion.getLevel: entity construction only, as vanilla does
    private static boolean trySpawningAt(Config config, WorldGenLevel level, BlockPos pos, RandomSource random) {
        ServerLevel serverLevel = level.getLevel();
        Entity vehicle = config.entity().create(serverLevel);
        if (vehicle == null) return false;
        config.data().boatType().ifPresent(wood -> {
            if (vehicle instanceof Boat boat) boat.setVariant(wood.toVanillaBoatOrOak());
            if (vehicle instanceof WoodTypedVehicle typed) typed.setWorldgenWoodType(wood);
        });
        if (vehicle instanceof ContainerEntity container) {
            config.data().lootTable().ifPresent(id -> { container.setLootTable(id); container.setLootTableSeed(random.nextLong()); });
        }
        vehicle.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 360f * random.nextFloat(), 0f);
        for (EntityType<?> type : config.passengers()) {
            Entity passenger = type.create(serverLevel);
            if (passenger == null) continue;
            passenger.moveTo(vehicle.getX(), vehicle.getY(), vehicle.getZ(), vehicle.getYRot(), 0f);
            if (passenger.startRiding(vehicle)) vehicle.positionRider(passenger);
        }
        if (!hasRoom(level, vehicle)) return false;                              // H11 guard, WorldGenLevel only
        DifficultyInstance difficulty = level.getCurrentDifficultyAt(pos);
        // Optional "variant": pre-set before finalizeSpawn so PlundererEntity keeps it instead of rolling.
        PlundererVariant variant = config.variant().map(id -> {
            if (PlundererVariant.isKnown(id)) return PlundererVariant.byId(id);
            if (WARNED_VARIANTS.add(id))
                Contraband.LOGGER.warn("SpawnEntityWithPassengersFeature: unknown plunderer variant '{}', ignoring", id);
            return null;
        }).orElse(null);
        for (Entity e : vehicle.getSelfAndPassengers().toList()) {
            if (e instanceof Mob mob) {
                if (variant != null && mob instanceof PlundererEntity p) p.setVariant(variant);
                if (config.persistent()) mob.setPersistenceRequired();
                ForgeEventFactory.onFinalizeSpawn(mob, level, difficulty, MobSpawnType.STRUCTURE, null, null);
                if (mob.isSpawnCancelled()) {
                    if (mob == vehicle) return false;
                    mob.stopRiding();                                            // else ProtoChunk saves it inside the vehicle
                } else if (mob instanceof PlundererEntity plunderer) {
                    // Home = this worldgen spawn's vehicle position: the boat's for boat crew, or its own for deck
                    // crew (mob == vehicle, no boat). Structure-spawned only; spawn-egg/spawner/command plunderers
                    // get no home, matching upstream (which has no home concept at all).
                    plunderer.setShipHome(vehicle.blockPosition());
                }
            }
        }
        // D3 (cannon-restock r3): guaranteed starting ammo for a spawned cannon boat, bypassing the lazy
        // loot table entirely (a boat's own loot roll can land empty/arrow/bomb, none of which the crew's
        // MOB_AMMO allowlist can fire). Sampled once here, after all placement/spawn-cancel checks, before
        // the vehicle is added to the level.
        config.data().initialCannonballs().ifPresent(provider -> {
            if (vehicle instanceof CannonBoatEntity cannonBoat) {
                cannonBoat.setItem(1, new ItemStack(ModRegistry.CANNONBALL_ITEM.get(), provider.sample(random)));
            }
        });
        level.addFreshEntityWithPassengers(vehicle);
        return true;
    }

    private static boolean hasRoom(WorldGenLevel level, Entity vehicle) {
        for (Entity e : vehicle.getSelfAndPassengers().toList()) {
            AABB box = e.getBoundingBox();
            VoxelShape entityShape = Shapes.create(box);
            for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ),
                                                     BlockPos.containing(box.maxX - 1.0E-7, box.maxY - 1.0E-7, box.maxZ - 1.0E-7))) {
                if (!isWritable(level, p)) return false;
                VoxelShape shape = level.getBlockState(p).getCollisionShape(level, p);
                if (!shape.isEmpty() && Shapes.joinIsNotEmpty(shape.move(p.getX(), p.getY(), p.getZ()), entityShape, BooleanOp.AND))
                    return false;
            }
        }
        double r = vehicle.getBbWidth() * 0.5 + 0.25;
        AABB near = vehicle.getBoundingBox().inflate(r, 0.5, r);
        if (!level.getEntities(vehicle, near, e -> true).isEmpty()) return false;  // ServerLevel (/place); empty on WorldGenRegion
        return !pendingEntityIn(level.getChunk(vehicle.blockPosition()), near);
    }

    /** Entities already queued in this proto chunk (two boats from two pool slots must not overlap). */
    private static boolean pendingEntityIn(ChunkAccess chunk, AABB box) {
        if (!(chunk instanceof ProtoChunk proto) || chunk instanceof ImposterProtoChunk) return false;
        for (CompoundTag tag : proto.getEntities()) {
            ListTag p = tag.getList("Pos", Tag.TAG_DOUBLE);
            if (p.size() == 3 && box.contains(p.getDouble(0), p.getDouble(1), p.getDouble(2))) return true;
        }
        return false;
    }

    public record Config(EntityType<?> entity, List<EntityType<?>> passengers, int spread,
                         StructureTemplatePool.Projection projection, int attempts, RuleTest groundRule,
                         boolean persistent, ExtraData data, Optional<String> variant) implements FeatureConfiguration {

        /** Strict: BuiltInRegistries.ENTITY_TYPE.byNameCodec() turns an unknown id into a pig (correction 1). */
        static final Codec<EntityType<?>> ENTITY = ResourceLocation.CODEC.comapFlatMap(Config::entityById, EntityType::getKey);

        private static DataResult<EntityType<?>> entityById(ResourceLocation id) {
            Optional<EntityType<?>> t = BuiltInRegistries.ENTITY_TYPE.getOptional(id);
            return t.isPresent() ? DataResult.success(t.get()) : DataResult.error(() -> "Unknown entity type: " + id);
        }

        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                ENTITY.fieldOf("entity").forGetter(Config::entity),
                StrOpt.of(ENTITY.listOf(), "passengers", List.of()).forGetter(Config::passengers),
                StrOpt.of(Codec.intRange(0, 15), "spread", 0).forGetter(Config::spread),
                StrOpt.of(StructureTemplatePool.Projection.CODEC, "projection", StructureTemplatePool.Projection.RIGID).forGetter(Config::projection),
                StrOpt.of(Codec.intRange(1, 64), "attempts", 1).forGetter(Config::attempts),
                StrOpt.of(RuleTest.CODEC, "ground_rule", AlwaysTrueTest.INSTANCE).forGetter(Config::groundRule),
                StrOpt.of(Codec.BOOL, "persistent", true).forGetter(Config::persistent),
                StrOpt.of(ExtraData.CODEC, "data", ExtraData.EMPTY).forGetter(Config::data),
                StrOpt.of(Codec.STRING, "variant").forGetter(Config::variant)
        ).apply(i, Config::new));
    }

    public record ExtraData(Optional<WoodType> boatType, Optional<ResourceLocation> lootTable,
                            Optional<IntProvider> initialCannonballs) {
        public static final ExtraData EMPTY = new ExtraData(Optional.empty(), Optional.empty(), Optional.empty());
        public static final Codec<ExtraData> CODEC = RecordCodecBuilder.create(i -> i.group(
                StrOpt.of(WoodType.CODEC, "boat_type").forGetter(ExtraData::boatType),
                StrOpt.of(ResourceLocation.CODEC, "loot_table").forGetter(ExtraData::lootTable),
                StrOpt.of(IntProvider.CODEC, "initial_cannonballs").forGetter(ExtraData::initialCannonballs)
        ).apply(i, ExtraData::new));
    }
}
