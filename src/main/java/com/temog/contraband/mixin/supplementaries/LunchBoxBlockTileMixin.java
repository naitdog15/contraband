// F1.1 - mirrors Supplementaries 3.9.9 common/block/tiles/LunchBoxBlockTile.java:30-31,95-123,154-161 (colour
// field, save/load, sync; update tag reduced to the colour). Translation spec s3.7.
package com.temog.contraband.mixin.supplementaries;

import com.temog.contraband.content.lunchbasket.LunchBasketColorHolder;
import com.temog.contraband.content.lunchbasket.LunchBasketDye;
import net.mehvahdjukaar.supplementaries.common.block.tiles.LunchBoxBlockTile;
import net.mehvahdjukaar.supplementaries.common.block.tiles.OpeneableContainerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(LunchBoxBlockTile.class)
public abstract class LunchBoxBlockTileMixin extends OpeneableContainerBlockEntity implements LunchBasketColorHolder {

    @Unique
    private int contraband$color = LunchBasketDye.NO_COLOR;

    protected LunchBoxBlockTileMixin(BlockEntityType<?> type, BlockPos pos, BlockState state, int size) {
        super(type, pos, state, size);   // never called
    }

    @Override
    public int contraband$getColor() { return this.contraband$color; }

    @Override
    public void contraband$setColor(int rgb) {
        int c = rgb == LunchBasketDye.NO_COLOR ? rgb : (rgb & 0xFFFFFF);
        if (c == this.contraband$color) return;
        this.contraband$color = c;
        this.setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (this.contraband$color != LunchBasketDye.NO_COLOR) tag.putInt(LunchBasketDye.BE_COLOR_KEY, this.contraband$color);
    }

    // Also runs on the client: IForgeBlockEntity.handleUpdateTag / onDataPacket both call load. An absent key means
    // "no colour".
    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        int old = this.contraband$color;
        this.contraband$color = tag.contains(LunchBasketDye.BE_COLOR_KEY, Tag.TAG_INT)
                ? tag.getInt(LunchBasketDye.BE_COLOR_KEY) & 0xFFFFFF : LunchBasketDye.NO_COLOR;
        // The tint is baked into the chunk mesh; if the mesh was built before this packet, rebuild it.
        if (old != this.contraband$color && this.level != null && this.level.isClientSide) {
            BlockState s = this.getBlockState();
            this.level.sendBlockUpdated(this.worldPosition, s, s, Block.UPDATE_IMMEDIATE);
        }
    }

    // Colour only: never ship the food to every nearby client (3.9.9 sends the full save).
    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        if (this.contraband$color != LunchBasketDye.NO_COLOR) tag.putInt(LunchBasketDye.BE_COLOR_KEY, this.contraband$color);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {   // exact vanilla return type: no covariant bridge
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
