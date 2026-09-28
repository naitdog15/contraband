// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/block/blocks/BuntingWallBlock.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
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
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class BuntingWallBlock extends HorizontalDirectionalBlock implements IColored {
    // H :24-27. Literal boxes; FACING = direction away from the wall, support sits at pos.relative(FACING.getOpposite())
    protected static final VoxelShape SHAPE_NORTH = Block.box(0, 0, 15, 16, 16, 16);
    protected static final VoxelShape SHAPE_SOUTH = Block.box(0, 0, 0, 16, 16, 1);
    protected static final VoxelShape SHAPE_EAST  = Block.box(0, 0, 0, 1, 16, 16);
    protected static final VoxelShape SHAPE_WEST  = Block.box(15, 0, 0, 16, 16, 16);

    private final DyeColor color;

    public BuntingWallBlock(DyeColor color, Properties properties) {
        super(properties);
        this.color = color;
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return switch (s.getValue(FACING)) {           // enum switch expression: Java 14+, fine on 17
            case SOUTH -> SHAPE_SOUTH; case EAST -> SHAPE_EAST; case WEST -> SHAPE_WEST; default -> SHAPE_NORTH;
        };
    }
    @Override public VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return Shapes.empty(); }

    @Override public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {       // H :55-61
        Direction facing = state.getValue(FACING);
        BlockPos support = pos.relative(facing.getOpposite());
        return level.getBlockState(support).isFaceSturdy(level, support, facing);
    }

    @Override public BlockState updateShape(BlockState state, Direction dir, BlockState neighbor,
                                            LevelAccessor level, BlockPos pos, BlockPos neighborPos) {  // H :63-66
        return dir.getOpposite() == state.getValue(FACING) && !state.canSurvive(level, pos)
                ? Blocks.AIR.defaultBlockState() : state;
    }

    @Nullable @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {            // H :94-111, verbatim
        BlockState st = this.defaultBlockState();
        for (Direction d : ctx.getNearestLookingDirections()) {
            if (d.getAxis().isHorizontal()) {
                st = st.setValue(FACING, d.getOpposite());
                if (st.canSurvive(ctx.getLevel(), ctx.getClickedPos())) return st;
            }
        }
        return null;
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING); }

    @Override public DyeColor getColor() { return this.color; }

    // --- 1.20.1 additions (s2): lang reuse, pick-block, flammability ---
    @Override public String getDescriptionId() { return BuntingRegistry.descriptionId(this.color); }
    @Override public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) { return BuntingItem.getColored(this.color); }
    @Override public int getFlammability(BlockState s, BlockGetter l, BlockPos p, Direction d) { return 100; }     // burnOdds
    @Override public int getFireSpreadSpeed(BlockState s, BlockGetter l, BlockPos p, Direction d) { return 60; }   // igniteOdds
}
