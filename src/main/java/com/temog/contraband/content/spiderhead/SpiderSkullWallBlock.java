// Ported from Supplementaries 3.9.9 common/block/blocks/SpiderSkullWallBlock.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.spiderhead;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.WallSkullBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

public class SpiderSkullWallBlock extends WallSkullBlock {
    public SpiderSkullWallBlock(BlockBehaviour.Properties properties) {
        super(SpiderSkullBlock.TYPE, properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SpiderSkullBlockTile(pos, state);
    }
}
