package com.temog.contraband.content.netheritedoor;

import net.mehvahdjukaar.supplementaries.common.block.blocks.NetheriteDoorBlock;
import net.mehvahdjukaar.supplementaries.common.block.blocks.NetheriteTrapdoorBlock;
import net.mehvahdjukaar.supplementaries.common.block.tiles.KeyLockableTile;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraftforge.event.level.BlockEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Locked netherite doors and trapdoors resist players without the key (config netherite_doors.unbreakable).
 * Supplementaries 1.21 reads the lock at the broken position only, so the upper half of a door, which has no lock,
 * could still be broken; this listener checks the lower half's lock for it.
 */
public final class NetheriteDoorProtection {
    private NetheriteDoorProtection() {}

    /**
     * BreakEvent at HIGH (NetheriteDoorFeature). Server only: Forge posts it from ServerPlayerGameMode.destroyBlock
     * before tool damage, drops and break particles, and resends the block to the player when it is cancelled.
     * There is deliberately no mining-speed hook: the client never receives the password, and a server-only slowdown
     * would leave a pending delayed break in ServerPlayerGameMode that stalls this player's later breaks.
     */
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!NetheriteDoorFeature.isActive()) return;
        Player player = event.getPlayer();
        if (player == null || player.isCreative()) return;
        BlockState state = event.getState();
        String lockName = lockName(state.getBlock());
        if (lockName == null) return;
        KeyLockableTile lock = findLock(event.getLevel(), event.getPos(), state);
        // No lock, or never keyed: anyone may break it.
        if (lock == null || lock.getPassword() == null) return;
        // The lookup and action-bar message Supplementaries uses to open this door and to guard its own unbreakable
        // safes: Curios key slots, then the inventory; "locked" or "incorrect key" when it fails.
        if (!lock.testIfHasCorrectKey(player, lock.getPassword(), true, lockName)) {
            event.setCanceled(true);
        }
    }

    /** Supplementaries' message name for the block ("door" or "trapdoor"), or null if the block is not covered. */
    @Nullable
    private static String lockName(Block block) {
        if (block instanceof NetheriteDoorBlock) return "door";
        if (block instanceof NetheriteTrapdoorBlock) return "trapdoor";
        return null;
    }

    /** The lock guarding this block. A door keeps its lock on the lower half only. */
    @Nullable
    private static KeyLockableTile findLock(BlockGetter level, BlockPos pos, BlockState state) {
        BlockPos lockPos = pos;
        if (state.getBlock() instanceof NetheriteDoorBlock && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER) {
            lockPos = pos.below();
            if (!level.getBlockState(lockPos).is(state.getBlock())) return null;
        }
        return level.getBlockEntity(lockPos) instanceof KeyLockableTile tile ? tile : null;
    }
}
