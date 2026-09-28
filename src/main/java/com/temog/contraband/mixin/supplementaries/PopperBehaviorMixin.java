// E3: colours Supplementaries 3.1.43 PopperBehavior.fire (common/block/fire_behaviors/PopperBehavior.java:16-23) as
// 3.9.9 does (:17-26).
package com.temog.contraband.mixin.supplementaries;

import com.temog.contraband.content.confetti.ConfettiBursts;
import net.mehvahdjukaar.supplementaries.common.block.fire_behaviors.PopperBehavior;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PopperBehavior.class, remap = false)
public abstract class PopperBehaviorMixin {

    @Inject(method = "fire(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;FILnet/minecraft/world/entity/player/Player;)Z",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void contraband$fireColoured(ItemStack stack, ServerLevel level, Vec3 firePos, Vec3 direction, float power,
                                          int inaccuracy, @Nullable Player owner, CallbackInfoReturnable<Boolean> cir) {
        if (ConfettiBursts.tryFireColoured(stack, level, firePos, direction, power, owner)) {
            cir.setReturnValue(true);
        }
    }
}
