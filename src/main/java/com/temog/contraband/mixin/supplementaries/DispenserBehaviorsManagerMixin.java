// F1.6(b): skips registerPlaceBlock(LUNCH_BASKET) in Supplementaries 3.1.43 DispenserBehaviorsManager.registerBehaviors,
// which overwrites the emptying behaviour Supplementaries registers earlier in the same method. Splitting this from
// the slimeball fix (DispenserBehaviorsManagerSlimeballMixin) follows CONVENTIONS s8 "one behaviour fix per mixin class".
package com.temog.contraband.mixin.supplementaries;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.temog.contraband.content.smallfixes.SmallFixesFeature;
import net.mehvahdjukaar.moonlight.api.util.DispenserHelper;
import net.mehvahdjukaar.supplementaries.common.block.dispenser.DispenserBehaviorsManager;
import net.mehvahdjukaar.supplementaries.reg.ModRegistry;
import net.minecraft.world.level.ItemLike;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(DispenserBehaviorsManager.class)
public abstract class DispenserBehaviorsManagerMixin {

    @WrapWithCondition(method = "registerBehaviors", remap = false,
            at = @At(value = "INVOKE", remap = false,
                    target = "Lnet/mehvahdjukaar/moonlight/api/util/DispenserHelper$Event;registerPlaceBlock(Lnet/minecraft/world/level/ItemLike;)V"))
    private static boolean contraband$skipBasketPlaceBlock(DispenserHelper.Event event, ItemLike item) {
        return !(SmallFixesFeature.enabled() && item == ModRegistry.LUNCH_BASKET.get());
    }
}
