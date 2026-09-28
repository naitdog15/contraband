package com.temog.contraband.core.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.mehvahdjukaar.moonlight.api.misc.StrOpt;
import net.mehvahdjukaar.supplementaries.configs.CommonConfigs;
import net.mehvahdjukaar.supplementaries.reg.ModConstants;
import net.mehvahdjukaar.supplementaries.reg.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

public final class CannonRotationProcessor extends StructureProcessor {
    public static final Codec<CannonRotationProcessor> CODEC = RecordCodecBuilder.create(i -> i.group(
            StrOpt.of(Codec.BOOL, "reroll_items", false).forGetter(p -> p.rerollItems)
    ).apply(i, CannonRotationProcessor::new));

    private final boolean rerollItems;
    public CannonRotationProcessor(boolean rerollItems) { this.rerollItems = rerollItems; }

    @SuppressWarnings("deprecation") // StructureProcessor.processBlock: CappedProcessor still calls it directly
    @Override
    public StructureTemplate.StructureBlockInfo processBlock(LevelReader level, BlockPos offset, BlockPos pos,
            StructureTemplate.StructureBlockInfo original, StructureTemplate.StructureBlockInfo current, StructurePlaceSettings settings) {
        if (current.nbt() == null || !current.state().is(ModRegistry.CANNON.get())) return current;
        CompoundTag tag = current.nbt().copy();                                  // never mutate the template's NBT
        if (tag.contains("yaw", Tag.TAG_ANY_NUMERIC)) {
            tag.putFloat("yaw", transformYaw(tag.getFloat("yaw"), settings.getMirror(), settings.getRotation()));
        }
        if (rerollItems) {
            long seed = Mth.getSeed(current.pos()) ^ (level instanceof WorldGenLevel wgl ? wgl.getSeed() : 0L);
            tag.put("Items", rollItems(RandomSource.create(seed)));
            tag.remove("LootTable");
            tag.remove("LootTableSeed");
        }
        return new StructureTemplate.StructureBlockInfo(current.pos(), current.state(), tag);
    }

    /** yaw 0/90/180/270 fire N/E/S/W (CannonBlockTile.java:404 + Vec3.java:223-229). Template order: mirror, then rotate. */
    static float transformYaw(float yaw, Mirror mirror, Rotation rotation) {
        float y = switch (mirror) {
            case FRONT_BACK -> -yaw;          // invert X
            case LEFT_RIGHT -> 180f - yaw;    // invert Z
            default -> yaw;
        };
        return Mth.wrapDegrees(y + 90f * rotation.ordinal());
    }

    /** Mirrors H loot_table/loot/galleon/cannon.json; slot 0 gunpowder only (CannonBlockTile.java:308-311). */
    static ListTag rollItems(RandomSource r) {
        ListTag items = new ListTag();
        if (r.nextInt(8) != 0) put(items, 0, new ItemStack(Items.GUNPOWDER, r.nextIntBetweenInclusive(5, 45)));
        boolean ball = CommonConfigs.isEnabled(ModConstants.CANNONBALL_NAME);
        boolean bomb = CommonConfigs.isEnabled(ModConstants.BOMB_NAME);
        int roll = r.nextInt(1 + 2 + (ball ? 4 : 0) + (bomb ? 2 : 0));
        if (roll >= 1) {
            roll -= 1;
            if (roll < 2) put(items, 1, new ItemStack(Items.ARROW, r.nextIntBetweenInclusive(10, 40)));
            else if (ball && (roll -= 2) < 4) put(items, 1, new ItemStack(ModRegistry.CANNONBALL_ITEM.get(), r.nextIntBetweenInclusive(7, 16)));
            else put(items, 1, new ItemStack(ModRegistry.BOMB_ITEM.get(), r.nextIntBetweenInclusive(8, 30)));
        }
        return items;
    }

    private static void put(ListTag items, int slot, ItemStack stack) {
        stack.setCount(Math.min(stack.getCount(), stack.getMaxStackSize()));
        CompoundTag t = stack.save(new CompoundTag());
        t.putByte("Slot", (byte) slot);
        items.add(t);
    }

    @Override protected StructureProcessorType<?> getType() { return CoreWorldgenRegistry.CANNON_ROTATION.get(); }
}
