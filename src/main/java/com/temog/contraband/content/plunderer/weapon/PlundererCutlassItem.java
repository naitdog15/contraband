package com.temog.contraband.content.plunderer.weapon;

import java.util.List;

import javax.annotation.Nullable;

import com.temog.contraband.config.ContrabandConfig;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * Plunderer's Cutlass: a sword with a passive Backstab (see {@link CutlassEvents}), a right-click Lunge and a
 * sneak + right-click Shadow Step. The two active abilities share one item cooldown and are server-side only.
 */
public class PlundererCutlassItem extends SwordItem {
    public PlundererCutlassItem(Properties props) {
        super(CutlassTier.INSTANCE, 3, -2.2F, props);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        boolean step = player.isShiftKeyDown();
        if (level.isClientSide) {
            // consume when an ability is plausible so the client does not also send a use packet for the other hand
            boolean plausible = CutlassCombat.canUseAbilities(player) && (step || player.onGround());
            return plausible ? InteractionResultHolder.consume(stack) : InteractionResultHolder.pass(stack);
        }
        if (!(player instanceof ServerPlayer sp) || !ContrabandConfig.Plunderer.WEAPONS_ENABLED.get()
                || !CutlassCombat.canUseAbilities(player) || player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.pass(stack);
        }
        if (step) {
            if (!CutlassCombat.shadowStep(sp)) return InteractionResultHolder.pass(stack);
            player.getCooldowns().addCooldown(this, CutlassCombat.STEP_COOLDOWN);
            stack.hurtAndBreak(2, player, p -> p.broadcastBreakEvent(hand));
        } else {
            if (!player.onGround() || !CutlassCombat.lunge(sp, stack)) return InteractionResultHolder.pass(stack);
            player.getCooldowns().addCooldown(this, CutlassCombat.LUNGE_COOLDOWN);
            stack.hurtAndBreak(1, player, p -> p.broadcastBreakEvent(hand));
        }
        player.swing(hand, true);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.contraband.plunderer_cutlass.tooltip.backstab", ItemStack.ATTRIBUTE_MODIFIER_FORMAT.format(CutlassCombat.BACKSTAB_MULTIPLIER)).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.contraband.plunderer_cutlass.tooltip.lunge").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.contraband.plunderer_cutlass.tooltip.step").withStyle(ChatFormatting.GRAY));
    }
}
