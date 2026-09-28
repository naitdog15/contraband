// Ported from Supplementaries 3.9.9 common/block/tiles/PignataBlockTile.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.pignata;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Empty block entity; exists only to carry {@link PignataBlockTileRenderer}. */
public class PignataBlockTile extends BlockEntity {
    public static final int DATA_VERSION = 1;

    public PignataBlockTile(BlockPos pos, BlockState state) {
        super(PignataRegistry.PIGNATA_TILE.get(), pos, state);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt("ContrabandDataVersion", DATA_VERSION);   // CONVENTIONS s15
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        migrate(tag);
    }

    // Also runs client-side from handleUpdateTag (TRANSLATION-GUIDE s9 trap); safe, nothing here touches the level.
    static void migrate(CompoundTag tag) {
        // v1: nothing to migrate.
    }

    // Forge's default render bounding box is the collision shape (z from 3 px), which would cull the snout
    // (z 0..5 px) and the 1-px hook plate (z -1..0 px). Widen it by 1 px towards north only (spec s3.2 / R3).
    @Override
    public AABB getRenderBoundingBox() {
        BlockPos p = this.worldPosition;
        return new AABB(p.getX(), p.getY(), p.getZ() - 0.0625, p.getX() + 1, p.getY() + 1, p.getZ() + 1);
    }
}
