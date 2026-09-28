// B2s: mirrors Supplementaries 3.9.9 common/block/cannon/BallisticTrajectory.java:486-488 (drag == 1 gravity).
package com.temog.contraband.mixin.supplementaries;

import com.temog.contraband.content.blockcannon.BlockCannonFeature;
import com.temog.contraband.core.cannon.ballistics.BallisticTrajectory;
import net.mehvahdjukaar.supplementaries.client.cannon.CannonTrajectory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = CannonTrajectory.class, remap = false)
public abstract class CannonTrajectoryMixin {

    @Inject(method = "arcY(DFFF)D", at = @At("HEAD"), cancellable = true, remap = false)
    private static void contraband$dragOneGravity(double t, float g, float d, float v0y,
                                                  CallbackInfoReturnable<Double> cir) {
        if (d == 1 && g != 0 && BlockCannonFeature.fixesActive()) {
            cir.setReturnValue(BallisticTrajectory.arcY(t, g, d, v0y));
        }
    }
}
