// Ported from Supplementaries 3.9.9 common/block/blocks/SpiderSkullBlock.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.spiderhead;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

public class SpiderSkullBlock extends SkullBlock {
    public static final SkullBlock.Type TYPE = new SkullBlock.Type() {};   // 1.20.1: empty interface

    public SpiderSkullBlock(BlockBehaviour.Properties properties) {
        super(TYPE, properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SpiderSkullBlockTile(pos, state);
    }
}
