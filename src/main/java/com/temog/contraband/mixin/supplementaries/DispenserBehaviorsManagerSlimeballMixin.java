// F1.6(c): Supplementaries 3.1.43 DispenserBehaviorsManager.registerBehaviors gates slimeballs on KEY_NAME
// (ordinal 1 of three isEnabled(KEY_NAME) calls) inside the axe||jar||key loop; 3.9.9 moved this registration out of
// the loop behind its own THROWABLE_SLIMEBALLS-gated tag. Split from DispenserBehaviorsManagerMixin (CONVENTIONS s8
// "one behaviour fix per mixin class"). SmallFixesFeature#registerSlimeballs registers the correctly gated
// replacement (SlimeballDispenseBehavior) outside the loop.
package com.temog.contraband.mixin.supplementaries;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.temog.contraband.content.smallfixes.SmallFixesFeature;
import net.mehvahdjukaar.supplementaries.common.block.dispenser.DispenserBehaviorsManager;
import net.mehvahdjukaar.supplementaries.reg.ModConstants;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(DispenserBehaviorsManager.class)
public abstract class DispenserBehaviorsManagerSlimeballMixin {

    @WrapOperation(method = "registerBehaviors", remap = false,
            at = @At(value = "INVOKE", ordinal = 1, remap = false,
                    target = "Lnet/mehvahdjukaar/supplementaries/configs/CommonConfigs;isEnabled(Ljava/lang/String;)Z"))
    private static boolean contraband$moveSlimeballGate(String key, Operation<Boolean> original) {
        boolean value = original.call(key);
        if (!ModConstants.KEY_NAME.equals(key)) return value;       // shape changed: do not touch other gates
        return SmallFixesFeature.enabled() ? false : value;          // registered by SmallFixesFeature instead
    }
}
