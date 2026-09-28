package com.temog.contraband.core.worldgen;

import com.mojang.serialization.Codec;
import com.temog.contraband.integration.quark.QuarkGoldBars;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

public final class GoldBarsUpgradeProcessor extends StructureProcessor {
    public static final GoldBarsUpgradeProcessor INSTANCE = new GoldBarsUpgradeProcessor();
    public static final Codec<GoldBarsUpgradeProcessor> CODEC = Codec.unit(() -> INSTANCE);
    public static final String MARKER_KEY = "ContrabandMarker";     // written by the C0 converter, C0.md:299-305
    public static final String MARKER_GOLD_BARS = "gold_bars";

    @SuppressWarnings("deprecation") // StructureProcessor.processBlock: CappedProcessor still calls it directly
    @Override
    public StructureTemplate.StructureBlockInfo processBlock(LevelReader level, BlockPos offset, BlockPos pos,
            StructureTemplate.StructureBlockInfo original, StructureTemplate.StructureBlockInfo current, StructurePlaceSettings settings) {
        CompoundTag nbt = current.nbt();
        if (nbt == null || !MARKER_GOLD_BARS.equals(nbt.getString(MARKER_KEY))) return current;   // native iron bars untouched
        BlockState state = current.state();
        Block gold = QuarkGoldBars.blockIfEnabled();
        if (gold != null) state = gold.withPropertiesOf(state);     // north/east/south/west/waterlogged carry over (Quark block props unverified)
        return new StructureTemplate.StructureBlockInfo(current.pos(), state, null);   // marker stripped in every case
    }

    @Override protected StructureProcessorType<?> getType() { return CoreWorldgenRegistry.GOLD_BARS_UPGRADE.get(); }
}
