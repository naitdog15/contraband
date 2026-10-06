package com.temog.contraband.core.worldgen;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * W4 (DESIGN2 s6.1): BellBlock (1.20.1) overrides neither rotate nor mirror, so a template bell keeps its saved FACING in a
 * rotated/mirrored placement: a wall bell then faces air, rings from the wrong faces and pops off at the first neighbour
 * update (SinglePoolElement places with knownShape, so nothing fixes it at placement). Apply the template transform here.
 * The bell's own mirror/rotate stay no-ops, so this never applies twice.
 */
public final class BellRotationProcessor extends StructureProcessor {
    public static final BellRotationProcessor INSTANCE = new BellRotationProcessor();
    public static final Codec<BellRotationProcessor> CODEC = Codec.unit(() -> INSTANCE);

    @SuppressWarnings("deprecation") // StructureProcessor.processBlock: CappedProcessor still calls it directly
    @Override
    public StructureTemplate.StructureBlockInfo processBlock(LevelReader level, BlockPos offset, BlockPos pos,
            StructureTemplate.StructureBlockInfo original, StructureTemplate.StructureBlockInfo current, StructurePlaceSettings settings) {
        if (!(current.state().getBlock() instanceof BellBlock)) return current;
        Direction facing = current.state().getValue(BellBlock.FACING);
        Direction placed = settings.getRotation().rotate(settings.getMirror().mirror(facing));   // template order: mirror, then rotate
        if (placed == facing) return current;
        return new StructureTemplate.StructureBlockInfo(current.pos(), current.state().setValue(BellBlock.FACING, placed), current.nbt());
    }

    @Override protected StructureProcessorType<?> getType() { return CoreWorldgenRegistry.BELL_ROTATION.get(); }
}
