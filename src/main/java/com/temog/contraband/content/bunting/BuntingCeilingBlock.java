// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/block/blocks/BuntingCeilingBlock.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.bunting;

import net.mehvahdjukaar.moonlight.api.block.IColored;
import net.mehvahdjukaar.supplementaries.common.items.BuntingItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class BuntingCeilingBlock extends Block implements IColored {
    protected static final VoxelShape SHAPE_Z = Block.box(0, 0, 7, 16, 16, 9);   // H :28
    protected static final VoxelShape SHAPE_X = Block.box(7, 0, 0, 9, 16, 16);   // H :29 (SHAPE_Z turned 90 degrees)
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;

    private final DyeColor color;

    public BuntingCeilingBlock(DyeColor color, Properties properties) {
        super(properties);
        this.color = color;
        // upstream registers no default; the implicit default is the first value, X. Made explicit, same result.
        this.registerDefaultState(this.stateDefinition.any().setValue(AXIS, Direction.Axis.X));
    }

    @Override public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return s.getValue(AXIS) == Direction.Axis.Z ? SHAPE_Z : SHAPE_X;
    }
    @Override public VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return Shapes.empty(); }

    @Override public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {       // H :53-58
        BlockPos above = pos.above();
        return level.getBlockState(above).isFaceSturdy(level, above, Direction.DOWN);
    }

    @Override public BlockState updateShape(BlockState state, Direction dir, BlockState neighbor,
                                            LevelAccessor level, BlockPos pos, BlockPos neighborPos) {  // H :60-63
        return dir == Direction.UP && !state.canSurvive(level, pos) ? Blocks.AIR.defaultBlockState() : state;
    }

    // H :83-86 cycles the axis for everything except CLOCKWISE_180, including NONE (REVIEWED-PLAN s8 defect). Fixed:
    @Override public BlockState rotate(BlockState state, Rotation rotation) {
        return switch (rotation) {
            case CLOCKWISE_90, COUNTERCLOCKWISE_90 -> state.cycle(AXIS);
            default -> state;                                  // NONE, CLOCKWISE_180
        };
    }
    // mirror: BlockBehaviour default (returns state) is correct for an axis.

    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {                     // H :88-91
        return this.defaultBlockState().setValue(AXIS, ctx.getHorizontalDirection().getAxis());
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(AXIS); }

    @Nullable @Override public DyeColor getColor() { return this.color; }

    // same four 1.20.1 additions as the wall block:
    @Override public String getDescriptionId() { return BuntingRegistry.descriptionId(this.color); }
    @Override public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) { return BuntingItem.getColored(this.color); }
    @Override public int getFlammability(BlockState s, BlockGetter l, BlockPos p, Direction d) { return 100; }
    @Override public int getFireSpreadSpeed(BlockState s, BlockGetter l, BlockPos p, Direction d) { return 60; }
}
