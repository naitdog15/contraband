// D2: continuous pulleys take over winding (H common/block/tiles/PulleyBlockTile.java:114-154, 323-324).
package com.temog.contraband.mixin.supplementaries;

import com.temog.contraband.content.pulley.ContinuousPulleysFeature;
import com.temog.contraband.content.pulley.PulleyStepQueue;
import net.mehvahdjukaar.supplementaries.common.block.tiles.PulleyBlockTile;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PulleyBlockTile.class, remap = false)
public abstract class PulleyBlockTileMixin {

    @Inject(method = "rotateDirectly", at = @At("HEAD"), cancellable = true)
    private void contraband$queueContinuousStep(Rotation rot, CallbackInfoReturnable<Boolean> cir) {
        if (rot != Rotation.CLOCKWISE_90 && rot != Rotation.COUNTERCLOCKWISE_90) return;
        PulleyBlockTile self = (PulleyBlockTile) (Object) this;
        Level level = self.getLevel();
        if (level == null || !ContinuousPulleysFeature.isActive()) return;
        if (level.isClientSide) {                  // lot3 F4: never predict the instant removal
            cir.setReturnValue(false);
            return;
        }
        if (!(level instanceof ServerLevel serverLevel)) return;   // odd server-side fake levels keep the instant path
        PulleyStepQueue.enqueue(serverLevel, self.getBlockPos(), rot == Rotation.COUNTERCLOCKWISE_90);
        cir.setReturnValue(true);
    }

    @Inject(method = "rotateIndirect", at = @At("HEAD"), cancellable = true)
    private void contraband$noPassThroughWhileContinuous(Player player, InteractionHand hand, Block ropeBlock,
            Direction moveDir, boolean retracting, CallbackInfoReturnable<Boolean> cir) {
        PulleyBlockTile self = (PulleyBlockTile) (Object) this;
        Level level = self.getLevel();
        if (level == null || !ContinuousPulleysFeature.isActive()) return;
        if (!level.isClientSide && PulleyStepQueue.isInstantFallbackRunning()) return;
        cir.setReturnValue(false);                 // H passRopeThroughInstantly :324
    }
}
