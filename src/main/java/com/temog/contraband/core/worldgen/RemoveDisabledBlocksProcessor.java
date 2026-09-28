// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/worldgen/RemoveDisabledBlocksProcessor.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.core.worldgen;

import com.mojang.serialization.Codec;
import net.mehvahdjukaar.moonlight.api.util.Utils;
import net.mehvahdjukaar.supplementaries.configs.CommonConfigs;
import net.mehvahdjukaar.supplementaries.reg.ModConstants;
import net.mehvahdjukaar.supplementaries.reg.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

public final class RemoveDisabledBlocksProcessor extends StructureProcessor {
    public static final RemoveDisabledBlocksProcessor INSTANCE = new RemoveDisabledBlocksProcessor();
    public static final Codec<RemoveDisabledBlocksProcessor> CODEC = Codec.unit(() -> INSTANCE);

    /** Built on first use (JVM class init is thread-safe; worldgen runs on several threads). Replaces H ModSetup.java:57. */
    private static final class Table {
        static final Map<Block, Replacement> MAP = build();

        private static Map<Block, Replacement> build() {
            Map<Block, Replacement> m = new IdentityHashMap<>();
            add(m, ModRegistry.CANNON, Blocks.AIR);
            add(m, ModRegistry.URN, Blocks.AIR);
            add(m, ModRegistry.STICK_BLOCK, Blocks.AIR);
            add(m, ModRegistry.GLOBE, Blocks.AIR);
            add(m, ModRegistry.CANNONBALL, Blocks.AIR);
            add(m, ModRegistry.JAR, Blocks.AIR);
            add(m, ModRegistry.ASH_BLOCK, Blocks.AIR);
            addAll(m, ModRegistry.FLAGS.values(), ModConstants.FLAG_NAME, Blocks.AIR);
            add(m, ModRegistry.SAFE, Blocks.CHEST);
            add(m, ModRegistry.ROPE_KNOT, ModConstants.ROPE_NAME, Blocks.IRON_BARS);
            add(m, ModRegistry.ROPE, Blocks.IRON_BARS);
            addAll(m, ModRegistry.CANDLE_HOLDERS.values(), ModConstants.CANDLE_HOLDER_NAME, Blocks.TORCH);
            add(m, ModRegistry.GOLD_DOOR, Blocks.DARK_OAK_DOOR);
            add(m, ModRegistry.GOLD_TRAPDOOR, Blocks.DARK_OAK_TRAPDOOR);                         // fix: upstream :45 used DARK_OAK_DOOR
            add(m, ModRegistry.SCONCE, ModConstants.SCONCE_NAME, Blocks.TORCH);
            add(m, ModRegistry.SCONCE_WALL, ModConstants.SCONCE_NAME, Blocks.WALL_TORCH);         // fix: missing upstream
            add(m, ModRegistry.SCONCE_GREEN, ModConstants.SCONCE_NAME, Blocks.TORCH);             // fix: upstream :48 used WALL_TORCH
            add(m, ModRegistry.SCONCE_WALL_GREEN, ModConstants.SCONCE_NAME, Blocks.WALL_TORCH);   // fix: missing upstream
            add(m, ModRegistry.SCONCE_SOUL, ModConstants.SCONCE_NAME, Blocks.SOUL_TORCH);
            add(m, ModRegistry.SCONCE_WALL_SOUL, ModConstants.SCONCE_NAME, Blocks.SOUL_WALL_TORCH);
            add(m, ModRegistry.SCONCE_LEVER, Blocks.WALL_TORCH);
            // GOLD_BARS dropped: not in 3.1.43; the converter writes marked iron bars instead (C0 T6)
            return m;
        }

        private static void add(Map<Block, Replacement> m, Supplier<? extends Block> from, Block to) {
            add(m, from, Utils.getID(from.get()).getPath(), to);
        }

        private static void add(Map<Block, Replacement> m, Supplier<? extends Block> from, String configKey, Block to) {
            m.put(from.get(), new Replacement(configKey, to::withPropertiesOf));
        }

        private static <A extends Block> void addAll(Map<Block, Replacement> m, Iterable<Supplier<A>> fromBlocks, String configKey, Block to) {
            for (Supplier<? extends Block> from : fromBlocks) {
                add(m, from, configKey, to);
            }
        }
    }

    @SuppressWarnings("deprecation")
    @Override
    public StructureTemplate.StructureBlockInfo processBlock(LevelReader level, BlockPos offset, BlockPos pos,
            StructureTemplate.StructureBlockInfo original, StructureTemplate.StructureBlockInfo current, StructurePlaceSettings settings) {
        Replacement r = Table.MAP.get(current.state().getBlock());
        if (r == null || CommonConfigs.isEnabled(r.configKey())) return current;               // read at use time (CONVENTIONS s6)
        return new StructureTemplate.StructureBlockInfo(current.pos(), r.transform().apply(current.state()), current.nbt());
    }

    @Override
    protected StructureProcessorType<?> getType() { return CoreWorldgenRegistry.REMOVE_DISABLED_BLOCKS.get(); }

    private record Replacement(String configKey, UnaryOperator<BlockState> transform) {}
}
