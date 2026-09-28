// D1: mirrors Supplementaries 3.9.9 common/items/RopeItem.java:30-43 (#1915 rope walk-down).
package com.temog.contraband.mixin.supplementaries;

import com.temog.contraband.content.rope.RopeWalkDown;
import net.mehvahdjukaar.supplementaries.common.items.RopeItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(RopeItem.class)
public abstract class RopeItemMixin {

    @ModifyVariable(method = "place", at = @At("HEAD"), argsOnly = true)
    private BlockPlaceContext contraband$walkDownToChainEnd(BlockPlaceContext context) {
        return RopeWalkDown.redirect(context);
    }
}
