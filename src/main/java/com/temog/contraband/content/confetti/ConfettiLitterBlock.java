// Ported from Supplementaries 3.9.9 common/block/blocks/ConfettiLitterBlock.java (Supplementaries Team License 1.5;
// redistribution permitted by the owner, see README credits). AMOUNT property from
// common/block/ModBlockProperties.java:77. canSurvive uses the 3.9.9-fixed MultifaceBlock.canAttachTo(DOWN, below)
// form (E3.md s0 item 4), not the 3.7.7 buggy Direction.UP form.
package com.temog.contraband.content.confetti;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.function.BiFunction;

public class ConfettiLitterBlock extends HorizontalDirectionalBlock {
    public static final IntegerProperty AMOUNT = IntegerProperty.create("confetti_amount", 1, 4);

    // H/.../ConfettiLitterBlock.java:29-39; singleEncompassing() (1.21-only) -> Shapes.create(bounds()) here.
    private static final BiFunction<Direction, Integer, VoxelShape> SHAPE_BY_PROPERTIES = Util.memoize((direction, amount) -> {
        VoxelShape[] quarters = { Block.box(8, 0, 8, 16, 1, 16), Block.box(8, 0, 0, 16, 1, 8),
                                  Block.box(0, 0, 0, 8, 1, 8),  Block.box(0, 0, 8, 8, 1, 16) };
        VoxelShape shape = Shapes.empty();
        for (int i = 0; i < amount; ++i) {
            shape = Shapes.or(shape, quarters[Math.floorMod(i - direction.get2DDataValue(), 4)]);
        }
        return Shapes.create(shape.bounds());   // amount >= 1, so never empty
    });

    public ConfettiLitterBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(AMOUNT, 1));
    }

    @Override
    public boolean canBeReplaced(BlockState state, BlockPlaceContext ctx) {
        return ctx.getItemInHand().is(ConfettiRegistry.popper()) && state.getValue(AMOUNT) < 4
                || super.canBeReplaced(state, ctx);
    }

    @Override
    public VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return Shapes.empty();
    }

    @Override
    public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return SHAPE_BY_PROPERTIES.apply(s.getValue(FACING), s.getValue(AMOUNT));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState existing = ctx.getLevel().getBlockState(ctx.getClickedPos());
        return existing.is(this) ? existing.setValue(AMOUNT, Math.min(4, existing.getValue(AMOUNT) + 1))
                : defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    public BlockState updateShape(BlockState s, Direction d, BlockState n, LevelAccessor l, BlockPos p, BlockPos np) {
        return !canSurvive(s, l, p) ? Blocks.AIR.defaultBlockState() : super.updateShape(s, d, n, l, p, np);
    }

    @Override
    public boolean canSurvive(BlockState s, LevelReader level, BlockPos pos) {
        BlockPos below = pos.below();
        return MultifaceBlock.canAttachTo(level, Direction.DOWN, below, level.getBlockState(below));
    }

    @Override
    public ItemStack getCloneItemStack(BlockGetter l, BlockPos p, BlockState s) {
        return new ItemStack(ConfettiRegistry.popper());
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, AMOUNT);
    }
}
