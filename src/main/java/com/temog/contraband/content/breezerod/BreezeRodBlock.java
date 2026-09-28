// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/block/blocks/BreezeRodBlock.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.breezerod;

import net.mehvahdjukaar.supplementaries.common.block.blocks.StickBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class BreezeRodBlock extends StickBlock {

    @Nullable
    private Item fallbackItem;

    public BreezeRodBlock(Properties properties) {
        super(properties, 0); // the 1-arg StickBlock ctor sets fire spread 60 (src120 StickBlock.java:69-71)
        this.registerDefaultState(this.stateDefinition.any().setValue(WATERLOGGED, Boolean.FALSE)
                .setValue(AXIS_Y, true).setValue(AXIS_X, false).setValue(AXIS_Z, false));
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextFloat() > 0.2f) return;
        List<Direction.Axis> axes = new ArrayList<>(3);
        for (var e : AXIS2PROPERTY.entrySet()) {
            if (state.getValue(e.getValue())) axes.add(e.getKey());
        }
        if (axes.isEmpty()) return;

        Direction.Axis axis = axes.get(random.nextInt(axes.size()));
        double along = random.nextDouble();
        double x = pos.getX() + (axis == Direction.Axis.X ? along : 0.5);
        double y = pos.getY() + (axis == Direction.Axis.Y ? along : 0.5);
        double z = pos.getZ() + (axis == Direction.Axis.Z ? along : 0.5);
        level.addParticle(BreezeRodRegistry.WIND_SWIRL.get(), x, y, z, axis.ordinal(), 0, 0);
    }

    /**
     * Moonlight maps this block to the ntrials rod in Item.BY_BLOCK only when the placement registers
     * (AdditionalItemPlacementsAPI.java:112). With either toggle off, or if anything called asItem() before that
     * (Block.asItem caches AIR for good, Block.java:461-466), drops and pick-block would be empty. Fall back to
     * the ntrials rod so placed rods are never deleted.
     */
    @Override
    public Item asItem() {
        Item item = super.asItem();
        if (item != Items.AIR) return item;
        if (this.fallbackItem == null) {
            Item rod = BreezeRodRegistry.ntrialsBreezeRod();
            if (rod == null || rod == Items.AIR) return Items.AIR; // do not cache a miss
            this.fallbackItem = rod;
        }
        return this.fallbackItem;
    }
}
