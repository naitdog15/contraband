// E3: mirrors Supplementaries 3.9.9 common/items/ConfettiPopperItem.java:58-63 (place only when sneaking, or when
// stacking onto litter). Style precedent: content/bunting/BuntingPlacement.java.
package com.temog.contraband.content.confetti;

import net.mehvahdjukaar.moonlight.api.item.additional_placements.AdditionalItemPlacement;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

public final class ConfettiLitterPlacement extends AdditionalItemPlacement {
    public ConfettiLitterPlacement(Block litter) {
        super(litter);
    }

    /** Mirrors H/common/items/ConfettiPopperItem.java:58-63: place only when sneaking, or when stacking onto litter. */
    @Override
    public InteractionResult overrideUseOn(UseOnContext ctx, @Nullable FoodProperties food) {
        if (!ConfettiFeature.isActive()) return InteractionResult.PASS;
        if (!ctx.isSecondaryUseActive()) {
            BlockPlaceContext place = new BlockPlaceContext(ctx);
            if (!place.canPlace() || !ctx.getLevel().getBlockState(place.getClickedPos()).is(getPlacedBlock())) {
                return InteractionResult.PASS;   // falls through to Item.useOn -> PASS -> Item.use pops confetti
            }
        }
        return super.overrideUseOn(ctx, food);   // BlockPlacerItem.mimicUseOn -> BlockItem.place
    }
}
