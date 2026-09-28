// Ported from Supplementaries 3.9.9 common/misc/block_movement/BlockMovementHelper.java (Supplementaries Team
// License 1.5; redistribution permitted by the owner, see README credits). isPushableIgnoringBlockEntities is a
// verbatim copy of Supplementaries 1.20.1-3.1.43 common/utils/RopeHelper.isPushable, itself a copy of vanilla
// PistonBaseBlock.isPushable without the "return !hasBlockEntity()" tail.
package com.temog.contraband.content.pulley;

import net.mehvahdjukaar.supplementaries.common.block.blocks.PulleyBlock;
import net.mehvahdjukaar.supplementaries.integration.CompatHandler;
import net.mehvahdjukaar.supplementaries.integration.QuarkCompat;
import net.mehvahdjukaar.supplementaries.reg.ModTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Server- and client-safe static rules shared by {@link PulleyStructureResolver} and
 *  {@link ContinuousPulleyMover}. D2.md section 3a lane A. */
public final class PulleyMovementRules {
    private PulleyMovementRules() {}

    public static boolean isSticky(BlockState state) {
        return state.isStickyBlock();
    }

    public static boolean canStickToEachOther(BlockState first, BlockState second) {
        return first.canStickTo(second) && second.canStickTo(first);
    }

    /** Piston rules without the block-entity refusal, plus the rope refusals of the instant path. */
    public static boolean isPullable(BlockState state, Level level, BlockPos pos, Direction moveDir,
                                      boolean allowDestroy, Direction approachDir) {
        if (state.getBlock() instanceof PulleyBlock) return false;
        if (state.is(ModTags.ROPE_PUSH_BLACKLIST)) return false;
        if (state.hasBlockEntity() && CompatHandler.QUARK && !QuarkCompat.canMoveBlockEntity(state)) return false;
        return isPushableIgnoringBlockEntities(state, level, pos, moveDir, allowDestroy, approachDir);
    }

    // Verbatim copy of Supplementaries 1.20.1-3.1.43 common/utils/RopeHelper.isPushable (private there) = vanilla
    // PistonBaseBlock.isPushable without "return !hasBlockEntity()".
    private static boolean isPushableIgnoringBlockEntities(BlockState state, Level level, BlockPos pos,
            Direction movementDirection, boolean allowDestroy, Direction pistonFacing) {
        if (pos.getY() >= level.getMinBuildHeight() && pos.getY() <= level.getMaxBuildHeight() - 1
                && level.getWorldBorder().isWithinBounds(pos)) {
            if (state.isAir()) {
                return true;
            } else if (!state.is(Blocks.OBSIDIAN) && !state.is(Blocks.CRYING_OBSIDIAN)
                    && !state.is(Blocks.RESPAWN_ANCHOR) && !state.is(Blocks.REINFORCED_DEEPSLATE)) {
                if (movementDirection == Direction.DOWN && pos.getY() == level.getMinBuildHeight()) {
                    return false;
                } else if (movementDirection == Direction.UP && pos.getY() == level.getMaxBuildHeight() - 1) {
                    return false;
                } else {
                    if (!state.is(Blocks.PISTON) && !state.is(Blocks.STICKY_PISTON)) {
                        if (state.getDestroySpeed(level, pos) == -1.0F) {
                            return false;
                        }
                        switch (state.getPistonPushReaction()) {
                            case BLOCK:
                                return false;
                            case DESTROY:
                                return allowDestroy;
                            case PUSH_ONLY:
                                return movementDirection == pistonFacing;
                            default:
                                break;
                        }
                    } else if (state.getValue(PistonBaseBlock.EXTENDED)) {
                        return false;
                    }
                    return true;
                }
            } else {
                return false;
            }
        } else {
            return false;
        }
    }
}
