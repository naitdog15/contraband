// Ported from Supplementaries 3.9.9 common/block/tiles/SpiderSkullBlockTile.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.spiderhead;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** {@code isValidBlockState} dropped (1.21/Fabric-only). Adds the {@code ContrabandDataVersion} stamp (CONVENTIONS s15). */
public class SpiderSkullBlockTile extends SkullBlockEntity {
    private static final String DATA_VERSION_KEY = "ContrabandDataVersion";
    private static final int DATA_VERSION = 1;

    public SpiderSkullBlockTile(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    @Override
    public BlockEntityType<?> getType() {
        return SpiderHeadRegistry.SPIDER_HEAD_TILE.get();
    }

    @Nullable
    @Override
    public ResourceLocation getNoteBlockSound() {
        return SpiderHeadRegistry.IMITATE_SPIDER.getId();
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt(DATA_VERSION_KEY, DATA_VERSION);   // CONVENTIONS s15
    }

    // Also runs client-side from handleUpdateTag (getUpdateTag -> saveWithoutMetadata is unaffected; load is what
    // client render state feeds through). Safe: nothing here touches the level.
    @Override
    public void load(CompoundTag tag) {
        super.load(migrate(tag));
    }

    static CompoundTag migrate(CompoundTag tag) {
        // v1: nothing to migrate.
        return tag;
    }
}
