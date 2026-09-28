// C1: mirrors Supplementaries 3.9.9 common/block/tiles/CannonBlockTile.java:358 (level == null guard).
package com.temog.contraband.mixin.supplementaries;

import net.mehvahdjukaar.supplementaries.common.block.tiles.CannonBlockTile;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Structure placement loads a template's cannon and calls setChanged() before the block entity has a level
 * (StructureTemplate.placeInWorld, worldgen), and 3.1.43 reads level.isClientSide there: an NPE that fails the
 * chunk and freezes the server retrying it. The trajectory is recomputed on the next setChanged() once placed.
 */
@Mixin(value = CannonBlockTile.class, remap = false)
public abstract class CannonTrajectoryWorldgenMixin {

    @Inject(method = "recomputeTrajectoryData()V", at = @At("HEAD"), cancellable = true, remap = false)
    private void contraband$skipWithoutLevel(CallbackInfo ci) {
        if (((BlockEntity) (Object) this).getLevel() == null) ci.cancel();
    }
}
