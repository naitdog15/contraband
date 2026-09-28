// Ported from Supplementaries 3.9.9 common/block/blocks/MovingPulleyBlock.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.pulley;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Technical block used while a pulley-carried column is animating (D2). Nothing else is overridden:
 * {@code onRemove} (-> finalTick), getDrops, empty getShape, BE-driven getCollisionShape, rotate/mirror,
 * isPathfindable=false all come from {@link MovingPistonBlock} and use {@code instanceof PistonMovingBlockEntity},
 * which our subclass satisfies.
 */
public class MovingPulleyBlock extends MovingPistonBlock {

    public MovingPulleyBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    /** The only way D2 (and the dev trigger) create the moving BE. Hides (does not override; the vanilla method
     *  is static) {@link MovingPistonBlock#newMovingBlockEntity}. */
    public static MovingPulleyBlockEntity newMovingBlockEntity(BlockPos pos, BlockState movingState, BlockState movedState,
                                                                 Direction direction, boolean extending, boolean isSourcePiston) {
        return new MovingPulleyBlockEntity(pos, movingState, movedState, direction, extending, isSourcePiston);
    }

    @Override
    @Nullable
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, PulleyRegistry.MOVING_PULLEY_BLOCK_ENTITY.get(), MovingPulleyBlockEntity::tick);
    }

    /** Deviation from head (null): lets a client that loads the chunk mid-move rebuild the BE from the chunk packet
     *  (getUpdateTag), so long animations stay visible and solid for late joiners. The empty BE is replaced by the
     *  mover's setBlockEntity on the same call; an orphan one (e.g. /setblock) lands AIR after 2 ticks. */
    @Override
    @Nullable
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MovingPulleyBlockEntity(pos, state);
    }
}
