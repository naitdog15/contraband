// Ported from Supplementaries 3.9.9 common/misc/block_movement/ContinuousPulleyMover.java (Supplementaries Team
// License 1.5; redistribution permitted by the owner, see README credits). destroyBlocksInTheWay uses the vanilla
// 1.20.1 PistonBaseBlock destruction sequence in place of the head's SuppPlatformStuff.onDestroyedByPushReaction.
package com.temog.contraband.content.pulley;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.PistonType;
import net.minecraft.world.level.gameevent.GameEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// continuous pulley motion, like PistonBaseBlock.moveBlocks. Runs identically on both sides (vanilla moveBlocks
// does too). No stack changes, sounds or packets in here.
public final class ContinuousPulleyMover {
    private ContinuousPulleyMover() {}

    public static void moveOneStep(Level level, PulleyStructureResolver resolvedStructure, int animationTicks) {
        List<BlockPos> toPush = resolvedStructure.getToPush();
        Direction pushDir = resolvedStructure.getPushDirection();

        Map<BlockPos, BlockState> slotsNotRefilledByMove = new HashMap<>();
        List<BlockState> originalStates = new ArrayList<>();
        Map<BlockPos, CompoundTag> carriedBeNbt = new HashMap<>();
        for (BlockPos pos : toPush) {
            BlockState state = level.getBlockState(pos);
            originalStates.add(state);
            slotsNotRefilledByMove.put(pos, state);
            if (state.hasBlockEntity()) {
                CompoundTag nbt = CarriedBlockEntities.captureAndDetach(level, pos);
                if (nbt != null) carriedBeNbt.put(pos.immutable(), nbt);
            }
        }
        Map<BlockPos, BlockState> retractedRopeStatesBeforeOverwrite = new HashMap<>();
        for (BlockPos retractedPos : resolvedStructure.getRopesRetractedIntoPulleys()) {
            retractedRopeStatesBeforeOverwrite.put(retractedPos.immutable(), level.getBlockState(retractedPos));
        }
        Map<BlockPos, BlockState> ropesEmergingFromPulleys = resolvedStructure.getRopesEmergingFromPulleys();

        List<BlockPos> toDestroy = resolvedStructure.getToDestroy();
        destroyBlocksInTheWay(level, toDestroy);

        Block movingBlock = PulleyRegistry.MOVING_PULLEY_BLOCK.get();
        for (int j = toPush.size() - 1; j >= 0; --j) {
            BlockPos srcPos = toPush.get(j);
            BlockState srcState = originalStates.get(j);
            BlockPos dstPos = srcPos.relative(pushDir);
            slotsNotRefilledByMove.remove(dstPos);
            BlockState movingState = movingBlock.defaultBlockState()
                    .setValue(MovingPistonBlock.FACING, pushDir)
                    .setValue(MovingPistonBlock.TYPE, PistonType.DEFAULT);
            level.setBlock(dstPos, movingState, 68);
            MovingPulleyBlockEntity movingBe = MovingPulleyBlock.newMovingBlockEntity(
                    dstPos, movingState, srcState, pushDir, true, false);
            movingBe.setAnimationDuration(animationTicks);
            BlockState ropeSlidingIntoPulley = retractedRopeStatesBeforeOverwrite.get(dstPos);
            if (ropeSlidingIntoPulley != null) {
                movingBe.setLeadingState(ropeSlidingIntoPulley);
            }
            BlockState ropeEmergingFromPulley = ropesEmergingFromPulleys.get(srcPos);
            if (ropeEmergingFromPulley != null) {
                movingBe.setLeadingState(ropeEmergingFromPulley);
                movingBe.setExtendPhantom(true);
            }
            CompoundTag srcBeNbt = carriedBeNbt.get(srcPos);
            if (srcBeNbt != null) {
                movingBe.setCarriedBlockEntityNbt(srcBeNbt);
            }
            level.setBlockEntity(movingBe);
        }

        BlockState air = Blocks.AIR.defaultBlockState();
        for (BlockPos vacated : slotsNotRefilledByMove.keySet()) {
            level.setBlock(vacated, air, 82);
        }

        for (Map.Entry<BlockPos, BlockState> entry : resolvedStructure.getRopesPlacedWithoutAnimation().entrySet()) {
            if (level.getBlockState(entry.getKey()).isAir()) {
                level.setBlock(entry.getKey(), entry.getValue(), 3);
            }
        }

        for (BlockPos pos : resolvedStructure.getRopesRemovedWithoutAnimation()) {
            level.setBlock(pos, level.getFluidState(pos).createLegacyBlock(), Block.UPDATE_ALL);
        }

        updateNeighboursLikeVanillaPiston(level, slotsNotRefilledByMove, toDestroy, toPush, originalStates);
    }

    // Vanilla 1.20.1 PistonBaseBlock destruction sequence (MC PistonBaseBlock.java:326-345-adjacent block) in
    // place of the head's SuppPlatformStuff.onDestroyedByPushReaction.
    private static void destroyBlocksInTheWay(Level level, List<BlockPos> toDestroy) {
        for (int j = toDestroy.size() - 1; j >= 0; --j) {
            BlockPos pos = toDestroy.get(j);
            BlockState state = level.getBlockState(pos);
            BlockEntity be = state.hasBlockEntity() ? level.getBlockEntity(pos) : null;
            Block.dropResources(state, level, pos, be);       // no-op on the client
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 18);
            level.gameEvent(GameEvent.BLOCK_DESTROY, pos, GameEvent.Context.of(state));
            if (!state.is(BlockTags.FIRE)) level.addDestroyBlockEffect(pos, state);
        }
    }

    private static void updateNeighboursLikeVanillaPiston(Level level, Map<BlockPos, BlockState> slotsNotRefilledByMove,
                                                          List<BlockPos> toDestroy, List<BlockPos> toPush, List<BlockState> originalStates) {
        BlockState air = Blocks.AIR.defaultBlockState();
        for (Map.Entry<BlockPos, BlockState> entry : slotsNotRefilledByMove.entrySet()) {
            BlockPos pos = entry.getKey();
            entry.getValue().updateIndirectNeighbourShapes(level, pos, 2);
            air.updateNeighbourShapes(level, pos, 2);
            air.updateIndirectNeighbourShapes(level, pos, 2);
        }

        for (int k = toDestroy.size() - 1; k >= 0; --k) {
            BlockPos pos = toDestroy.get(k);
            level.getBlockState(pos).updateIndirectNeighbourShapes(level, pos, 2);
            level.updateNeighborsAt(pos, level.getBlockState(pos).getBlock());
        }

        for (int k = toPush.size() - 1; k >= 0; --k) {
            BlockPos pos = toPush.get(k);
            level.updateNeighborsAt(pos, originalStates.get(k).getBlock());
        }
    }
}
