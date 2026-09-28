// F2.2: mirrors Supplementaries 3.9.9 common/block/blocks/FlowerBoxBlock.java:116-126 (no canSurvive override; ceiling box flips to floor).
package com.temog.contraband.mixin.supplementaries;

import com.temog.contraband.content.flowerbox.FlowerBoxFeature;
import net.mehvahdjukaar.supplementaries.common.block.blocks.FlowerBoxBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FlowerBoxBlock.class)
public abstract class FlowerBoxBlockMixin {

    /** 3.9.9 has no canSurvive override (vanilla default: true): a box hangs on any face and never pops. */
    @Inject(method = "canSurvive", at = @At("HEAD"), cancellable = true)
    private void contraband$alwaysSurvive(BlockState state, LevelReader level, BlockPos pos,
                                          CallbackInfoReturnable<Boolean> cir) {
        if (FlowerBoxFeature.isActive()) {
            cir.setReturnValue(true);
        }
    }

    /** 3.9.9 updateShape: a ceiling box whose block above is no longer solid becomes a floor box in place. */
    @SuppressWarnings("deprecation") // BlockStateBase.isSolid() is deprecated on 1.20.1; upstream makes the same call
    @Inject(method = "updateShape", at = @At("RETURN"), cancellable = true)
    private void contraband$ceilingToFloor(BlockState stateIn, Direction facing, BlockState facingState,
                                           LevelAccessor level, BlockPos currentPos, BlockPos facingPos,
                                           CallbackInfoReturnable<BlockState> cir) {
        if (facing != Direction.UP || !FlowerBoxFeature.isActive()) return;
        BlockState result = cir.getReturnValue();
        // RETURN also hits the AIR return, which the feature makes unreachable; the property check keeps it a no-op.
        if (result.hasProperty(FlowerBoxBlock.ATTACHMENT)
                && stateIn.getValue(FlowerBoxBlock.ATTACHMENT) == AttachFace.CEILING
                && !facingState.isSolid()) {
            cir.setReturnValue(result.setValue(FlowerBoxBlock.ATTACHMENT, AttachFace.FLOOR));
        }
    }
}
