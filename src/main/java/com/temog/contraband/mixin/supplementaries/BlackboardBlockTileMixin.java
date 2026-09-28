// F2.4: mirrors Supplementaries 3.9.9 common/block/tiles/BlackboardBlockTile.java:217-219 (distinct sound when a GUI drawing is saved).
package com.temog.contraband.mixin.supplementaries;

import com.temog.contraband.content.blackboard.BlackboardFeature;
import com.temog.contraband.content.blackboard.BlackboardRegistry;
import net.mehvahdjukaar.supplementaries.common.block.tiles.BlackboardBlockTile;
import net.minecraft.sounds.SoundEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(BlackboardBlockTile.class)
public abstract class BlackboardBlockTileMixin {

    /**
     * The one playSound in tryAcceptingClientPixels runs when a changed drawing arrives from the blackboard screen:
     * swap its SoundEvent (argument 2) from supplementaries:block.blackboard.draw to contraband's draw_complete.
     */
    // tryAcceptingClientPixels is Supplementaries-only (remap = false); Level.playSound is vanilla (m_5594_, remapped @At).
    // Supplementaries passes a literal null first argument, which binds to the Player overload, not the Entity one.
    @ModifyArg(method = "tryAcceptingClientPixels",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/Level;playSound(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)V",
                    remap = true),
            index = 2, remap = false)
    private SoundEvent contraband$drawCompleteSound(SoundEvent original) {
        return BlackboardFeature.isActive() ? BlackboardRegistry.DRAW_COMPLETE.get() : original;
    }
}
