// D5 dev-only trigger: single-block version of the 1.21 head's ContinuousPulleyMover (3.9.9
// common/misc/block_movement/ContinuousPulleyMover.java:54-86), run on both logical sides with the same inputs
// (translation/D5.md s3a item 7, "approach C in miniature").
package com.temog.contraband.content.pulley.dev;

import com.temog.contraband.content.pulley.CarriedBlockEntities;
import com.temog.contraband.content.pulley.MovingPulleyBlock;
import com.temog.contraband.content.pulley.MovingPulleyBlockEntity;
import com.temog.contraband.content.pulley.PulleyRegistry;
import net.mehvahdjukaar.supplementaries.reg.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.PistonType;

public final class DevPulleyMove {
    private DevPulleyMove() {}

    public static boolean canMove(Level level, BlockPos src, Direction dir) {
        BlockState s = level.getBlockState(src);
        return !s.isAir() && !s.is(PulleyRegistry.MOVING_PULLEY_BLOCK.get()) && !s.is(Blocks.MOVING_PISTON)
                && s.getDestroySpeed(level, src) >= 0 && level.getBlockState(src.relative(dir)).canBeReplaced();
    }

    public static boolean run(Level level, BlockPos src, Direction dir, int ticks, Mode mode) {
        if (!canMove(level, src, dir)) return false;
        BlockState moved = level.getBlockState(src);
        BlockPos dst = src.relative(dir);
        CompoundTag nbt = moved.hasBlockEntity() ? CarriedBlockEntities.captureAndDetach(level, src) : null;
        BlockState moving = PulleyRegistry.MOVING_PULLEY_BLOCK.get().defaultBlockState()
                .setValue(MovingPistonBlock.FACING, dir).setValue(MovingPistonBlock.TYPE, PistonType.DEFAULT);
        level.setBlock(dst, moving, 68);                                   // head flag, ContinuousPulleyMover.java:63
        MovingPulleyBlockEntity be = MovingPulleyBlock.newMovingBlockEntity(dst, moving, moved, dir, true, false);
        be.setAnimationDuration(ticks);
        if (mode != Mode.NONE) {
            be.setLeadingState(ModRegistry.ROPE.get().defaultBlockState());
            be.setExtendPhantom(mode == Mode.PHANTOM);
        }
        if (nbt != null) be.setCarriedBlockEntityNbt(nbt);
        level.setBlockEntity(be);
        level.setBlock(src, Blocks.AIR.defaultBlockState(), 82);           // head flag, ContinuousPulleyMover.java:85
        level.updateNeighborsAt(src, moved.getBlock());
        return true;
    }

    public enum Mode { NONE, LEADING, PHANTOM }
}
