// D2: static helpers over Supplementaries' own PulleyBlockTile (we cannot add members to it without a mixin).
// Ported from Supplementaries 3.9.9 common/block/tiles/PulleyBlockTile.java:241-283 (Supplementaries Team License
// 1.5; redistribution permitted by the owner, see README credits), plus the Contraband canWind guard (D2-U1/U2)
// and ropeColumnLength (own, for the max_column instant fallback). translation/D2.md s3a.
package com.temog.contraband.content.pulley;

import net.mehvahdjukaar.supplementaries.common.block.ModBlockProperties.Winding;
import net.mehvahdjukaar.supplementaries.common.block.tiles.PulleyBlockTile;
import net.mehvahdjukaar.supplementaries.common.utils.RopeHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import org.jetbrains.annotations.Nullable;

public final class PulleyWinding {
    private PulleyWinding() {}

    public static final Direction HANG = Direction.DOWN;   // H PulleyBlockTile.java:43

    @Nullable
    public static PulleyBlockTile pulleyAt(Level level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockEntity(pos) instanceof PulleyBlockTile t ? t : null;
    }

    /** H PulleyBlockTile.java:252-262. The rope currently wound on the pulley, or the one hanging below it. */
    @Nullable
    public static Block woundOrHangingRope(PulleyBlockTile tile) {
        ItemStack stack = tile.getDisplayedItem();
        if (!stack.isEmpty() && stack.getItem() instanceof BlockItem bi) return bi.getBlock();
        Level level = tile.getLevel();
        if (level == null) return null;
        Block hanging = level.getBlockState(tile.getBlockPos().relative(HANG)).getBlock();
        return PulleyBlockTile.getContentType(hanging.asItem()) != Winding.NONE ? hanging : null;
    }

    /** H PulleyBlockTile.java:241-246. */
    public static boolean isRopeColumnAnimating(Level level, BlockPos pulleyPos) {
        Block moving = PulleyRegistry.MOVING_PULLEY_BLOCK.get();
        BlockPos first = pulleyPos.relative(HANG);
        return level.getBlockState(first).is(moving) || level.getBlockState(first.relative(HANG)).is(moving);
    }

    /** Contraband guard (D2-U1/U2): same conditions as the 1.20.1 instant path, src120 PulleyBlockTile.java:99-107,
     *  126-127. Fixes the two head defects: an empty pulley with a rope hanging below it can no longer release free
     *  rope (extending requires an actual stack item), and a full stack refuses to pull instead of voiding the
     *  incoming segment. */
    public static boolean canWind(PulleyBlockTile tile, Block rope, boolean extending) {
        ItemStack stack = tile.getDisplayedItem();
        if (extending) return stack.getItem() instanceof BlockItem bi && bi.getBlock() == rope && stack.getCount() >= 1;
        return stack.isEmpty() || (stack.is(rope.asItem())
                && stack.getCount() + 1 <= Math.min(stack.getMaxStackSize(), tile.getMaxStackSize()));
    }

    /** Rope segments hanging below the pulley, counted up to (and possibly past, capped at) {@code stopAt}; stops
     *  early at an unloaded chunk (own helper, not ported: head has no max_column concept). */
    public static int ropeColumnLength(Level level, BlockPos pulleyPos, Block rope, int stopAt) {
        int count = 0;
        BlockPos pos = pulleyPos.relative(HANG);
        while (count < stopAt) {
            if (!level.isLoaded(pos) || !RopeHelper.isCorrectRope(rope, level.getBlockState(pos), HANG)) break;
            count++;
            pos = pos.relative(HANG);
        }
        return count;
    }

    /** H PulleyBlockTile.java:264-277. Server only: shrinks/grows the displayed stack and plays the sound. */
    public static void onRopeColumnStartedMoving(PulleyBlockTile tile, Block rope, boolean extending) {
        ItemStack stack = tile.getDisplayedItem();
        if (extending) {
            if (stack.isEmpty() || !stack.is(rope.asItem())) return;
            stack.shrink(1);
        } else if (stack.isEmpty()) {
            tile.setDisplayedItem(new ItemStack(rope));
        } else if (stack.is(rope.asItem()) && stack.getCount() < stack.getMaxStackSize()) {
            stack.grow(1);
        }
        tile.setChanged();   // ItemDisplayTile.java:62-70: also updates the pulley TYPE state
        playWindingSound(tile.getLevel(), tile.getBlockPos(), rope, extending);
    }

    /** H PulleyBlockTile.java:279-283. */
    private static void playWindingSound(@Nullable Level level, BlockPos pos, Block rope, boolean extending) {
        if (level == null) return;
        SoundType t = rope.defaultBlockState().getSoundType();
        level.playSound(null, pos, extending ? t.getPlaceSound() : t.getBreakSound(), SoundSource.BLOCKS,
                (t.getVolume() + 1.0F) / 2.0F, t.getPitch() * 0.8F);
    }
}
