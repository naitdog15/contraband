// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/block/blocks/GrouperBlock.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.grouper;

import com.temog.contraband.config.ContrabandConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.VariantHolder;
import net.minecraft.world.entity.animal.MushroomCow;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.VillagerDataHolder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Compares the two cells on its left and right (perpendicular to FACING) and emits 0, 7 or 15 from its back face, the
 * observer convention. Block mode by default; entity mode while both sides are open and grouper.compare_entities is on.
 * BlockBehaviour's deprecated methods are meant to be overridden (they are called through BlockState).
 */
@SuppressWarnings("deprecation")
public class GrouperBlock extends HorizontalDirectionalBlock {

    public static final EnumProperty<GrouperMatch> MATCH = EnumProperty.create("match", GrouperMatch.class);
    public static final BooleanProperty OPEN_SIDES = BooleanProperty.create("open_sides");
    private static final int MAX_ENTITIES_PER_SIDE = 16;
    private static final int ENTITY_SCAN_RATE = 8; // hopper rate

    public GrouperBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH).setValue(MATCH, GrouperMatch.NONE).setValue(OPEN_SIDES, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, MATCH, OPEN_SIDES);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rot) {
        return state.setValue(FACING, rot.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection().getOpposite();
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = this.defaultBlockState().setValue(FACING, facing)
                .setValue(OPEN_SIDES, hasOpenSides(level, pos, facing));
        GrouperMatch match = comparesEntities(state) ? GrouperMatch.NONE : findBlockMatch(level, pos, facing);
        return state.setValue(MATCH, match);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        if (!oldState.is(this) && comparesEntities(state)) {
            this.updateNextTick(level, pos);
        }
        if (state.getValue(MATCH) != GrouperMatch.NONE) {
            this.updateNeighborsBehind(level, pos, state);
        }
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock, BlockPos neighborPos,
                                boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
        if (neighborBlock == this) {
            this.updateNextTick(level, pos); // a grouper (possibly this one) notified us: defer, no update recursion
        } else {
            this.updateMatchState(state, level, pos);
        }
    }

    @Override
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighborState, LevelAccessor level,
                                  BlockPos pos, BlockPos neighborPos) {
        if (direction.getAxis() != state.getValue(FACING).getClockWise().getAxis()) return state;
        this.updateNextTick(level, pos);
        BlockPos otherPos = pos.relative(direction.getOpposite());
        boolean openSides = isOpenSide(neighborState, level, neighborPos, direction.getOpposite())
                && isOpenSide(level.getBlockState(otherPos), level, otherPos, direction);
        return state.setValue(OPEN_SIDES, openSides);
    }

    private void updateNextTick(LevelAccessor level, BlockPos pos) {
        if (!level.getBlockTicks().hasScheduledTick(pos, this)) {
            level.scheduleTick(pos, this, 1);
        }
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        Direction facing = state.getValue(FACING);
        if (!comparesEntities(state)) {
            this.updateMatchState(state, level, pos);
            return;
        }
        List<Entity> left = getEntitiesInside(level, pos.relative(facing.getCounterClockWise()));
        List<Entity> right = left.isEmpty() ? List.of() : getEntitiesInside(level, pos.relative(facing.getClockWise()));
        this.setMatch(state, level, pos, findEntityMatch(left, right));
        level.scheduleTick(pos, this, ENTITY_SCAN_RATE);
    }

    private void updateMatchState(BlockState state, Level level, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        if (comparesEntities(state)) {
            this.updateNextTick(level, pos);
            return;
        }
        this.setMatch(state, level, pos, findBlockMatch(level, pos, facing));
    }

    private void setMatch(BlockState state, Level level, BlockPos pos, GrouperMatch match) {
        // Contraband deviation: server authority. neighborChanged also runs on the client (block-update packets and
        // predicted placements set blocks with flag 1), and upstream would rewrite MATCH and notify the output locally.
        if (level.isClientSide || match == state.getValue(MATCH)) return;
        level.setBlockAndUpdate(pos, state.setValue(MATCH, match));
        this.updateNeighborsBehind(level, pos, state);
    }

    private void updateNeighborsBehind(Level level, BlockPos pos, BlockState state) {
        level.updateNeighborsAt(pos.relative(state.getValue(FACING).getOpposite()), this);
    }

    private static boolean isOpenSide(BlockState state, BlockGetter level, BlockPos pos, Direction towardsGrouper) {
        return !state.isFaceSturdy(level, pos, towardsGrouper);
    }

    private static boolean hasOpenSides(BlockGetter level, BlockPos pos, Direction facing) {
        BlockPos left = pos.relative(facing.getCounterClockWise());
        BlockPos right = pos.relative(facing.getClockWise());
        return isOpenSide(level.getBlockState(left), level, left, facing.getClockWise())
                && isOpenSide(level.getBlockState(right), level, right, facing.getCounterClockWise());
    }

    /**
     * Read at use time. On the client it only feeds placement prediction (COMMON is synced from a remote server on
     * login, CONVENTIONS s6); the server's value decides MATCH.
     */
    private static boolean comparesEntities(BlockState state) {
        return state.getValue(OPEN_SIDES) && ContrabandConfig.Grouper.COMPARE_ENTITIES.get();
    }

    private static List<Entity> getEntitiesInside(Level level, BlockPos pos) {
        List<Entity> entities = new ArrayList<>();
        level.getEntities(EntityTypeTest.forClass(Entity.class), new AABB(pos), EntitySelector.NO_SPECTATORS, entities,
                MAX_ENTITIES_PER_SIDE);
        return entities;
    }

    private static GrouperMatch findEntityMatch(List<Entity> left, List<Entity> right) {
        GrouperMatch match = GrouperMatch.NONE;
        for (Entity l : left) {
            for (Entity r : right) {
                if (l.getType() != r.getType()) continue;
                if (isExactEntityMatch(l, r)) return GrouperMatch.FULL;
                match = GrouperMatch.PARTIAL;
            }
        }
        return match;
    }

    private static boolean isExactEntityMatch(Entity a, Entity b) {
        if (a instanceof ItemEntity ia && b instanceof ItemEntity ib) {
            return ItemStack.isSameItemSameTags(ia.getItem(), ib.getItem());
        }
        if (a instanceof ItemFrame fa && b instanceof ItemFrame fb) {
            return ItemStack.isSameItemSameTags(fa.getItem(), fb.getItem());
        }
        if (a instanceof FallingBlockEntity fa && b instanceof FallingBlockEntity fb) {
            return fa.getBlockState() == fb.getBlockState();
        }
        if (a instanceof LivingEntity la && b instanceof LivingEntity lb && la.isBaby() != lb.isBaby()) return false;
        if (a.hasCustomName() || b.hasCustomName()) {
            return Objects.equals(a.getCustomName(), b.getCustomName());
        }
        if (a instanceof Sheep sa && b instanceof Sheep sb) return sa.getColor() == sb.getColor();
        // before VariantHolder: on 1.20.1 VillagerDataHolder extends VariantHolder<VillagerType>
        if (a instanceof VillagerDataHolder va && b instanceof VillagerDataHolder vb) {
            return va.getVillagerData().getProfession() == vb.getVillagerData().getProfession();
        }
        // Contraband compatibility branch: Forge 1.20.1's MushroomCow is not a VariantHolder (MushroomCow.java:44, its
        // VariantHolder import at :28 is unused). Meant to match upstream on 1.21.1; that half is unverified.
        if (a instanceof MushroomCow ma && b instanceof MushroomCow mb) return ma.getVariant() == mb.getVariant();
        if (a instanceof VariantHolder<?> va && b instanceof VariantHolder<?> vb) {
            return Objects.equals(va.getVariant(), vb.getVariant());
        }
        return false;
    }

    private static GrouperMatch findBlockMatch(BlockGetter level, BlockPos pos, Direction facing) {
        BlockState left = level.getBlockState(pos.relative(facing.getCounterClockWise()));
        BlockState right = level.getBlockState(pos.relative(facing.getClockWise()));
        if (left.isAir() || !left.is(right.getBlock())) return GrouperMatch.NONE;
        return left == right ? GrouperMatch.FULL : GrouperMatch.PARTIAL;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!isMoving && !state.is(newState.getBlock()) && state.getValue(MATCH) != GrouperMatch.NONE) {
            this.updateNeighborsBehind(level, pos, state);
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    @Override
    public boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    public int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return side == state.getValue(FACING) ? state.getValue(MATCH).power : 0;
    }

    @Override
    public int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return this.getSignal(state, level, pos, side);
    }

    /** Forge IForgeBlock.canConnectRedstone (a NeoForge-only override upstream): dust connects to the back only. */
    @Override
    public boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos, @Nullable Direction direction) {
        return direction == state.getValue(FACING);
    }
}
