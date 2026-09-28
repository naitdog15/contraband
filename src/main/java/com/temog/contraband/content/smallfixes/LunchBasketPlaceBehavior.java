package com.temog.contraband.content.smallfixes;

import net.mehvahdjukaar.moonlight.api.item.additional_placements.AdditionalItemPlacement;
import net.mehvahdjukaar.moonlight.api.item.additional_placements.AdditionalItemPlacementsAPI;
import net.mehvahdjukaar.moonlight.api.util.DispenserHelper;
import net.mehvahdjukaar.supplementaries.configs.CommonConfigs;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockSource;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.level.block.DispenserBlock;

/**
 * F1.6(b): dispenses a lunch basket by placing it in front, facing away from the dispenser (hanging when the
 * dispenser points down), keeping its custom name and contents. Registered at LOW priority so Supplementaries' own
 * {@code EmptyContainerItemBehavior} (NORMAL) wraps it: a basket with food inside is emptied one item per pulse
 * first, and only placed once empty (Q2 default (iii)). On a blocked front the placement fails and Moonlight falls
 * back to the previous behaviour in the chain (dropping the basket as an item).
 */
public class LunchBasketPlaceBehavior extends DispenserHelper.AdditionalDispenserBehavior {

    public LunchBasketPlaceBehavior(Item basket) {
        super(basket);
    }

    @Override
    protected InteractionResultHolder<ItemStack> customBehavior(BlockSource source, ItemStack stack) {
        // live gates: a config change between reloads PASSes to the fallback (vanilla drop)
        if (!SmallFixesFeature.enabled() || !CommonConfigs.Tools.LUNCH_BOX_PLACEABLE.get()) {
            return InteractionResultHolder.pass(stack);
        }
        AdditionalItemPlacement placement = AdditionalItemPlacementsAPI.getBehavior(stack.getItem());
        if (placement == null) return InteractionResultHolder.pass(stack);

        Direction dir = source.getBlockState().getValue(DispenserBlock.FACING);
        BlockPos front = source.getPos().relative(dir);
        // same context shape as Moonlight's PLACE_BLOCK_BEHAVIOR (ML/api/util/DispenserHelper.java)
        InteractionResult result = placement.overridePlace(
                new DirectionalPlaceContext(source.getLevel(), front, dir, stack, dir));
        // vanilla BlockItem.place already shrank the stack (player == null) and played the place sound
        return result.consumesAction() ? InteractionResultHolder.success(stack) : InteractionResultHolder.fail(stack);
    }
}
