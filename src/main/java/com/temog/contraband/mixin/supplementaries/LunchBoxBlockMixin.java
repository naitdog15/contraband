// F1.1 - mirrors Supplementaries 3.9.9 common/block/blocks/LunchBoxBlock.java:43,57,65,69-76,162-172 and
// LunchBoxBlockTile.java:125-146 (implicit components). Translation spec s3.6.
package com.temog.contraband.mixin.supplementaries;

import com.temog.contraband.content.lunchbasket.LunchBasketColorHolder;
import com.temog.contraband.content.lunchbasket.LunchBasketDye;
import net.mehvahdjukaar.moonlight.api.block.IWashable;
import net.mehvahdjukaar.supplementaries.common.block.blocks.LunchBoxBlock;
import net.mehvahdjukaar.supplementaries.common.block.tiles.LunchBoxBlockTile;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LunchBoxBlock.class)
public abstract class LunchBoxBlockMixin extends Block implements IWashable {

    protected LunchBoxBlockMixin(BlockBehaviour.Properties properties) { super(properties); }   // never called

    // A new BooleanProperty defaults to TRUE (StateDefinition.any() = first state, BooleanProperty values (true,false)).
    // The chunk-palette codec fills missing properties from Block::defaultBlockState, so this line is what makes
    // pre-Contraband baskets load undyed.
    @Inject(method = "<init>", at = @At("TAIL"))
    private void contraband$undyedByDefault(BlockBehaviour.Properties properties, CallbackInfo ci) {
        this.registerDefaultState(this.defaultBlockState().setValue(LunchBasketDye.DYED, false));
    }

    @Inject(method = "createBlockStateDefinition", at = @At("TAIL"))                  // SRG m_7926_
    private void contraband$addDyed(StateDefinition.Builder<Block, BlockState> builder, CallbackInfo ci) {
        builder.add(LunchBasketDye.DYED);
    }

    @Inject(method = "getStateForPlacement", at = @At("RETURN"), cancellable = true)  // SRG m_5573_
    private void contraband$placeDyed(BlockPlaceContext ctx, CallbackInfoReturnable<BlockState> cir) {
        BlockState s = cir.getReturnValue();
        if (s != null && s.hasProperty(LunchBasketDye.DYED)) {
            cir.setReturnValue(s.setValue(LunchBasketDye.DYED, LunchBasketDye.isDyed(ctx.getItemInHand())));
        }
    }

    // BlockItem.place calls setPlacedBy on both sides with the basket stack (Moonlight BlockPlacerItem.mimicPlace ->
    // BlockItem.place). Setting on the client too gives an instant tint; the server packet then confirms.
    @Inject(method = "setPlacedBy", at = @At("TAIL"))                                   // SRG m_6402_
    private void contraband$colourToTile(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer,
                                         ItemStack stack, CallbackInfo ci) {
        int c = LunchBasketDye.colorOrNone(stack);
        if (c != LunchBasketDye.NO_COLOR && level.getBlockEntity(pos) instanceof LunchBasketColorHolder h) {
            h.contraband$setColor(c);
        }
    }

    // One private static method serves getDrops, getCloneItemStack and the creative drop (A:...:108,124,135,140-151).
    @Inject(method = "saveTileToItem", at = @At("TAIL"), remap = false)                 // Supplementaries-only name
    private static void contraband$colourToItem(ItemStack stack, LunchBoxBlockTile tile, CallbackInfo ci) {
        LunchBasketDye.writeColor(stack, ((LunchBasketColorHolder) tile).contraband$getColor());
    }

    // Moonlight IWashable (not remapped). Soap checks the block first (A:common/utils/SoapWashableHelper.java:160-179)
    // and calls on both sides; mutate on the server only (CONVENTIONS s10), return the same result on both.
    @Override
    public boolean tryWash(Level level, BlockPos pos, BlockState state, Vec3 hitPos) {
        if (!state.hasProperty(LunchBasketDye.DYED) || !state.getValue(LunchBasketDye.DYED)) return false;
        if (!level.isClientSide) {
            if (level.getBlockEntity(pos) instanceof LunchBasketColorHolder h) h.contraband$setColor(LunchBasketDye.NO_COLOR);
            level.setBlockAndUpdate(pos, state.setValue(LunchBasketDye.DYED, false));
        }
        return true;
    }
}
