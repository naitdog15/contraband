// F2.4: mirrors Supplementaries 3.9.9 common/block/blocks/BlackboardBlock.java:159-164 (chalk sound when a drawn pixel changes colour).
package com.temog.contraband.mixin.supplementaries;

import com.temog.contraband.content.blackboard.BlackboardFeature;
import com.temog.contraband.content.blackboard.BlackboardRegistry;
import net.mehvahdjukaar.supplementaries.common.block.blocks.BlackboardBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlackboardBlock.class)
public abstract class BlackboardBlockMixin {

    /**
     * 3.9.9 plays the draw sound right after a pixel changes colour. In 1.20.1 use() the one setPixel call sits in that
     * branch, inside the server-only block, so the sound is broadcast once to every player in range.
     */
    // use overrides BlockBehaviour#use (m_6227_): remapped injector (HEAD-PLAN HD5); setPixel is Supplementaries-only.
    @Inject(method = "use",
            at = @At(value = "INVOKE",
                    target = "Lnet/mehvahdjukaar/supplementaries/common/block/tiles/BlackboardBlockTile;setPixel(IIB)V",
                    shift = At.Shift.AFTER, remap = false))
    private void contraband$playDrawSound(BlockState state, Level level, BlockPos pos, Player player,
                                          InteractionHand hand, BlockHitResult hit,
                                          CallbackInfoReturnable<InteractionResult> cir) {
        if (BlackboardFeature.isActive()) {
            level.playSound(null, pos, BlackboardRegistry.DRAW.get(), SoundSource.PLAYERS, 0.8f, 1.0f);
        }
    }
}
