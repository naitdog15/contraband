// F1.1 - mirrors Supplementaries 3.9.9 common/items/LunchBoxItem.java:104,110,199-201 (cooldown) and DYED_COLOR
// support (1.20.1 form: DyeableLeatherItem). Translation spec s3.5.
package com.temog.contraband.mixin.supplementaries;

import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.temog.contraband.config.ContrabandConfig;
import net.mehvahdjukaar.supplementaries.common.items.LunchBoxItem;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeableLeatherItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.temog.contraband.content.lunchbasket.LunchBasketCooldowns;

@Mixin(LunchBoxItem.class)
public abstract class LunchBoxItemMixin implements DyeableLeatherItem {

    // use (SRG m_7203_, remapped). HEAD: refuse a food on cooldown (H:...LunchBoxItem.java:104); remember the food.
    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void contraband$refuseFoodOnCooldown(Level level, Player player, InteractionHand hand,
                                                 CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir,
                                                 @Share("contraband$food") LocalRef<Item> food) {
        if (!ContrabandConfig.LunchBasket.ENABLED.get()) return;
        ItemStack basket = player.getItemInHand(hand);
        LunchBoxItem.Data data = LunchBoxItem.getLunchBoxData(basket);
        if (data == null || !data.canEatFrom()) return;
        ItemStack selected = data.getSelected();
        if (selected.isEmpty()) return;                    // Supplementaries' own fail path runs (A:.../LunchBoxItem.java:72-74)
        if (player.getCooldowns().isOnCooldown(selected.getItem())) {
            cir.setReturnValue(InteractionResultHolder.fail(basket));
            return;
        }
        food.set(selected.getItem());
    }

    // use RETURN: instant-use foods (H:...LunchBoxItem.java:107-110). RETURN is skipped when HEAD cancelled.
    @Inject(method = "use", at = @At("RETURN"))
    private void contraband$copyCooldownAfterUse(Level level, Player player, InteractionHand hand,
                                                 CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir,
                                                 @Share("contraband$food") LocalRef<Item> food) {
        Item f = food.get();
        if (f != null) LunchBasketCooldowns.copyFoodCooldown(player, f, (Item) (Object) this);
    }

    // finishUsingItem (SRG m_5922_, remapped). HEAD: remember the food before it is consumed/swapped (A:...:140-154).
    @Inject(method = "finishUsingItem", at = @At("HEAD"))
    private void contraband$rememberFood(ItemStack stack, Level level, LivingEntity entity,
                                         CallbackInfoReturnable<ItemStack> cir,
                                         @Share("contraband$food") LocalRef<Item> food) {
        if (!ContrabandConfig.LunchBasket.ENABLED.get() || !(entity instanceof Player)) return;
        LunchBoxItem.Data data = LunchBoxItem.getLunchBoxData(stack);
        if (data == null || !data.canEatFrom()) return;
        ItemStack selected = data.getSelected();
        if (!selected.isEmpty()) food.set(selected.getItem());
    }

    // finishUsingItem RETURN: the food's finishUsingItem has run (chorus fruit adds its cooldown there, server side).
    @Inject(method = "finishUsingItem", at = @At("RETURN"))
    private void contraband$copyCooldownAfterEating(ItemStack stack, Level level, LivingEntity entity,
                                                    CallbackInfoReturnable<ItemStack> cir,
                                                    @Share("contraband$food") LocalRef<Item> food) {
        Item f = food.get();
        if (f != null && entity instanceof Player p) LunchBasketCooldowns.copyFoodCooldown(p, f, (Item) (Object) this);
    }
}
