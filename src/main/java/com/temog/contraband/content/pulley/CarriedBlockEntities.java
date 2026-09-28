// Partly ported from Supplementaries 3.9.9 common/misc/block_movement/BlockMovementHelper.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.pulley;

import com.temog.contraband.Contraband;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import org.jetbrains.annotations.Nullable;

/** Static helpers; D2's mover calls {@link #captureAndDetach} and passes the result to
 *  {@code MovingPulleyBlockEntity.setCarriedBlockEntityNbt}. */
public final class CarriedBlockEntities {
    private CarriedBlockEntities() {}

    @Nullable
    public static CompoundTag captureAndDetach(Level level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) return null;
        CompoundTag nbt = be.saveWithFullMetadata();
        level.removeBlockEntity(pos);
        return nbt;
    }

    public static void restore(Level level, BlockPos pos, BlockState placed, CompoundTag nbt) {
        if (!placed.hasBlockEntity() || !(placed.getBlock() instanceof EntityBlock eb)) return;
        BlockEntity restored = eb.newBlockEntity(pos, placed);
        if (restored == null || !matchesCapturedType(restored, nbt)) return;
        restored.load(nbt); // old x/y/z keys are ignored by load (only loadStatic reads them)
        level.setBlockEntity(restored); // replaces the empty BE setBlock just created
        if (!level.isClientSide) { // push the restored data to clients (item shelves, signs)
            restored.setChanged();
            level.sendBlockUpdated(pos, placed, placed, Block.UPDATE_CLIENTS);
        }
    }

    public static boolean matchesCapturedType(BlockEntity be, CompoundTag nbt) {
        String id = nbt.getString("id");
        if (id.isEmpty()) return true;
        ResourceLocation type = ResourceLocation.tryParse(id);
        return type != null && be.getType() == BuiltInRegistries.BLOCK_ENTITY_TYPE.get(type);
    }

    /** Server only. Rebuilds the BE and spills its items; never voids them. Container first, then the Forge item cap. */
    public static void dropContents(Level level, BlockPos pos, BlockState movedState, CompoundTag nbt) {
        if (level.isClientSide || !(movedState.getBlock() instanceof EntityBlock eb)) return;
        BlockEntity be;
        try {
            be = eb.newBlockEntity(pos, movedState);
            if (be == null || !matchesCapturedType(be, nbt)) return;
            be.load(nbt);
        } catch (Exception e) {
            Contraband.LOGGER.warn("[Contraband] could not rebuild carried {} at {}", nbt.getString("id"), pos, e);
            return;
        }
        if (be instanceof Container c) {
            Containers.dropContents(level, pos, c);
            return;
        }
        be.getCapability(ForgeCapabilities.ITEM_HANDLER).ifPresent(h -> {
            for (int i = 0; i < h.getSlots(); i++) {
                ItemStack s = h.getStackInSlot(i);
                if (!s.isEmpty()) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), s.copy());
            }
        });
    }
}
