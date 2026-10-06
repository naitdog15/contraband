package com.temog.contraband.content.plunderer.weapon;

import java.util.List;

import javax.annotation.Nullable;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import com.temog.contraband.config.ContrabandConfig;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Flintlock Rifle. Two stages: hold use for 1.5 s to load (1 iron nugget + 1 gunpowder, consumed on load), then use to
 * fire a 40-block hitscan shot. The loaded state lives in the stack tag {@code Loaded}. Gunners ignore both.
 */
public class FlintlockRifleItem extends Item {
    private static final String LOADED = "Loaded";
    private static final int LOAD_TICKS = 30;
    private static final int FIRE_COOLDOWN = 20;
    private static final float PLAYER_DAMAGE = 9.0F;
    private static final double RANGE = 40.0;

    public FlintlockRifleItem(Properties props) {
        super(props);
    }

    public static boolean isLoaded(ItemStack stack) {
        return stack.hasTag() && stack.getTag().getBoolean(LOADED);
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
        if (slot != EquipmentSlot.MAINHAND) return super.getDefaultAttributeModifiers(slot);
        ImmutableMultimap.Builder<Attribute, AttributeModifier> b = ImmutableMultimap.builder();
        b.put(Attributes.ATTACK_DAMAGE, new AttributeModifier(BASE_ATTACK_DAMAGE_UUID, "Weapon modifier", 2.0,
                AttributeModifier.Operation.ADDITION));
        b.put(Attributes.ATTACK_SPEED, new AttributeModifier(BASE_ATTACK_SPEED_UUID, "Weapon modifier", -2.8,
                AttributeModifier.Operation.ADDITION));
        return b.build();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (isLoaded(stack)) {
            if (!level.isClientSide && !ContrabandConfig.Plunderer.WEAPONS_ENABLED.get()) return InteractionResultHolder.pass(stack);
            if (level.isClientSide) return InteractionResultHolder.consume(stack);
            if (!(player instanceof ServerPlayer sp)) return InteractionResultHolder.pass(stack);
            fire(sp, stack, hand);
            return InteractionResultHolder.consume(stack);
        }
        boolean enabled = level.isClientSide || ContrabandConfig.Plunderer.WEAPONS_ENABLED.get();
        if (enabled && (player.getAbilities().instabuild || (find(player, Items.IRON_NUGGET) != null
                && find(player, Items.GUNPOWDER) != null))) {
            player.startUsingItem(hand);
            return InteractionResultHolder.consume(stack);
        }
        if (!level.isClientSide && enabled) {
            player.displayClientMessage(Component.translatable("item.contraband.flintlock_rifle.no_ammo"), true);
        }
        return InteractionResultHolder.fail(stack);
    }

    private void fire(ServerPlayer player, ItemStack stack, InteractionHand hand) {
        ServerLevel level = player.serverLevel();
        stack.getOrCreateTag().remove(LOADED);
        if (stack.getTag().isEmpty()) stack.setTag(null);
        Vec3 look = player.getLookAngle();
        Vec3 eye = player.getEyePosition();
        RifleBallistics.fireAndTrace(level, player, eye, eye.add(look.scale(RANGE)), PLAYER_DAMAGE, RANGE, true);
        player.getCooldowns().addCooldown(this, FIRE_COOLDOWN);
        player.push(-look.x * 0.15, 0.05, -look.z * 0.15);
        player.hurtMarked = true;
        player.connection.send(new ClientboundSetEntityMotionPacket(player));
        stack.hurtAndBreak(1, player, p -> p.broadcastBreakEvent(hand));
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        if (!level.isClientSide && remaining == getUseDuration(stack) - LOAD_TICKS / 2) {   // half-way sound
            level.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.CROSSBOW_LOADING_MIDDLE,
                    SoundSource.PLAYERS, 0.8F, 1.0F);
        }
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int timeLeft) {
        // Like a crossbow: the load completes on release, so a held click can never roll straight into a shot.
        if (level.isClientSide || !(user instanceof Player player)) return;
        if (getUseDuration(stack) - timeLeft < LOAD_TICKS || isLoaded(stack)) return;
        if (!ContrabandConfig.Plunderer.WEAPONS_ENABLED.get()) return;
        if (!player.getAbilities().instabuild) {
            // the inventory may have changed during the load: check both before consuming either
            ItemStack ball = find(player, Items.IRON_NUGGET);
            ItemStack powder = find(player, Items.GUNPOWDER);
            if (ball == null || powder == null) return;
            ball.shrink(1);
            powder.shrink(1);
        }
        stack.getOrCreateTag().putBoolean(LOADED, true);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.CROSSBOW_LOADING_END,
                SoundSource.PLAYERS, 1.0F, 0.8F);
    }

    @Nullable
    private static ItemStack find(Player player, Item item) {
        if (player.getOffhandItem().is(item)) return player.getOffhandItem();
        for (ItemStack s : player.getInventory().items) {
            if (s.is(item)) return s;
        }
        return null;
    }

    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.BOW; }
    @Override public int getUseDuration(ItemStack stack) { return 72000; }   // released after LOAD_TICKS, see releaseUsing

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack repair) {
        return repair.is(Items.IRON_INGOT) || super.isValidRepairItem(stack, repair);
    }

    // the Loaded tag flipping or durability changing must not replay the re-equip bob
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || oldStack.getItem() != newStack.getItem();
    }

    @Override
    public boolean shouldCauseBlockBreakReset(ItemStack oldStack, ItemStack newStack) {
        return oldStack.getItem() != newStack.getItem();
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.contraband.flintlock_rifle.tooltip.ammo").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.contraband.flintlock_rifle.tooltip.reload").withStyle(ChatFormatting.GRAY));
        if (isLoaded(stack)) {
            tooltip.add(Component.translatable("item.contraband.flintlock_rifle.tooltip.loaded").withStyle(ChatFormatting.GOLD));
        }
    }
}
