package com.temog.contraband.content.plunderer.weapon;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javax.annotation.Nullable;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import com.temog.contraband.config.ContrabandConfig;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Flintlock Rifle. One shot per load, with a powder meter like the cannon's. In an inventory screen, click gunpowder
 * onto the rifle to fill the meter (4 charges per gunpowder, up to 8). Hold use with an unloaded rifle for 1.5 s and
 * release to ram a ball: the first nugget found in the off hand, the hotbar, then the rest of the inventory (crossbow
 * style; needs at least one charge). A loaded rifle is aimed (scope) by holding use and fires on release. A normal shot
 * burns a charge only by chance (config); a choke always burns one and throws the ball out. Gunners ignore all of this
 * and use RifleBallistics directly.
 */
public class FlintlockRifleItem extends Item {
    private static final String LOADED = "Loaded";
    private static final String POWDER = "Powder";
    private static final String BALL = "Ball";
    public static final int MAX_POWDER = 8;
    public static final int POWDER_PER_ITEM = 4;
    /** Hold time to ram a ball; the client charge animation reads it too (RifleClientExtensions). */
    public static final int LOAD_TICKS = 30;
    private static final int FIRE_COOLDOWN = 25;   // 1.25 s before the next shot or re-scope
    private static final int DRY_FIRE_COOLDOWN = 10;
    // a choke: the pan flashes, the charge burns and the ball is thrown out; reload to fire again (chance: config)
    private static final int CHOKE_COOLDOWN = 25;   // same 1.25 s delay as a shot
    private static final double RANGE = 40.0;
    private static final String DEFAULT_BALL = "minecraft:iron_nugget";   // pre-v2 saves: Loaded without a Ball tag

    /** Set by client/plunderer/rifle/RifleClient during mod construction (before items are built); untouched on a dedicated server. */
    public static Supplier<IClientItemExtensions> clientExtensions = () -> IClientItemExtensions.DEFAULT;

    public FlintlockRifleItem(Properties props) {
        super(props);
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(clientExtensions.get());
    }

    /** Ready to fire: a choke clears the flag, and a loaded rifle with an empty powder meter still fires. */
    public static boolean isLoaded(ItemStack stack) {
        return stack.hasTag() && stack.getTag().getBoolean(LOADED);
    }

    /** Item id of the nugget rammed into a loaded rifle ("" when none). */
    public static String ball(ItemStack stack) {
        return stack.hasTag() ? stack.getTag().getString(BALL) : "";
    }

    /** The loaded ball's item id; a rifle loaded before the Ball tag existed held an iron nugget. */
    private static String ballOrDefault(ItemStack stack) {
        String id = ball(stack);
        return id.isEmpty() ? DEFAULT_BALL : id;
    }

    public static int powder(ItemStack stack) {
        return stack.hasTag() ? stack.getTag().getInt(POWDER) : 0;
    }

    private static void setPowder(ItemStack stack, int charges) {
        if (charges <= 0) stack.getOrCreateTag().remove(POWDER);
        else stack.getOrCreateTag().putInt(POWDER, Math.min(charges, MAX_POWDER));
        if (stack.getTag().isEmpty()) stack.setTag(null);
    }

    private static void clearLoad(ItemStack stack) {
        if (!stack.hasTag()) return;
        stack.getTag().remove(LOADED);
        stack.getTag().remove(BALL);
        if (stack.getTag().isEmpty()) stack.setTag(null);
    }

    /** The ball to ram: off hand, then hotbar (inventory slots 0-8), then the rest of the main inventory. */
    @Nullable
    private static ItemStack findBall(Player player) {
        ItemStack off = player.getOffhandItem();
        if (!off.isEmpty() && RifleAmmo.isAmmo(off)) return off;
        for (ItemStack s : player.getInventory().items) {   // index 0-8 is the hotbar, so index order is the asked-for order
            if (!s.isEmpty() && RifleAmmo.isAmmo(s)) return s;
        }
        return null;
    }

    /** Same check on both sides so startUsingItem agrees; creative needs neither powder nor a nugget. */
    private static boolean canLoad(Player player, ItemStack rifle) {
        return player.getAbilities().instabuild || (powder(rifle) > 0 && findBall(player) != null);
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
        if (isLoaded(stack)) {   // aim
            if (!level.isClientSide && !ContrabandConfig.Plunderer.WEAPONS_ENABLED.get()) return InteractionResultHolder.pass(stack);
            player.startUsingItem(hand);
            if (!level.isClientSide) RifleBallistics.cue(level, player, RifleBallistics.Cue.COCK);
            return InteractionResultHolder.consume(stack);
        }
        boolean enabled = level.isClientSide || ContrabandConfig.Plunderer.WEAPONS_ENABLED.get();   // the client never reads the server toggle here
        if (enabled && canLoad(player, stack)) {   // load: hold to ram, completes on release (releaseUsing)
            player.startUsingItem(hand);
            if (!level.isClientSide) RifleBallistics.cue(level, player, RifleBallistics.Cue.LOAD_START);
            return InteractionResultHolder.consume(stack);
        }
        if (!level.isClientSide && enabled) {
            player.displayClientMessage(Component.translatable(powder(stack) <= 0
                    ? "item.contraband.flintlock_rifle.no_powder" : "item.contraband.flintlock_rifle.no_ammo"), true);
            RifleBallistics.cue(level, player, RifleBallistics.Cue.DRY_FIRE);
            // holding Use re-calls use() every 4 ticks (Minecraft.java:1984); without this the snap repeats 5x a second
            player.getCooldowns().addCooldown(this, DRY_FIRE_COOLDOWN);
        }
        return InteractionResultHolder.fail(stack);
    }

    /**
     * Bundle-style powder: gunpowder clicked onto the rifle in an inventory screen tops up the meter. Runs on both
     * sides so the client predicts the used gunpowder; the sound and message are server only. Nuggets are not clicked
     * in: hold use with the rifle to ram one.
     */
    @Override
    public boolean overrideOtherStackedOnMe(ItemStack stack, ItemStack other, Slot slot, ClickAction action,
                                            Player player, SlotAccess access) {
        if (!other.is(Items.GUNPOWDER)) return false;
        if (!slot.allowModification(player)) return false;
        boolean server = !player.level().isClientSide;
        if (server && !ContrabandConfig.Plunderer.WEAPONS_ENABLED.get()) return false;
        if (player.getCooldowns().isOnCooldown(this)) return true;
        boolean creative = player.getAbilities().instabuild;
        int charges = powder(stack);
        if (charges + POWDER_PER_ITEM > MAX_POWDER) {
            if (server) player.displayClientMessage(Component.translatable("item.contraband.flintlock_rifle.powder_full"), true);
            return true;
        }
        if (!creative) other.shrink(1);
        setPowder(stack, charges + POWDER_PER_ITEM);
        if (server) {
            RifleBallistics.cue(player.level(), player, RifleBallistics.Cue.LOAD_START);   // powder pours
            player.displayClientMessage(Component.translatable("item.contraband.flintlock_rifle.powder",
                    powder(stack), MAX_POWDER), true);
        }
        return true;
    }

    private void fire(ServerPlayer player, ItemStack stack, InteractionHand hand) {
        ServerLevel level = player.serverLevel();
        boolean creative = player.getAbilities().instabuild;
        String id = ballOrDefault(stack);
        if (level.random.nextFloat() < ContrabandConfig.PlundererRifle.CHOKE_CHANCE.get()) {
            // a choke: the pan flashes, the charge burns and the ball rolls out; the rifle must be reloaded.
            // No stopUsingItem here: releaseUsingItem ends the use itself, and stopping inside releaseUsing would post a false destroy event.
            if (!creative) setPowder(stack, powder(stack) - 1);
            clearLoad(stack);
            if (!creative) throwBall(player, id);   // creative never consumed a ball, so nothing is duplicated
            RifleBallistics.choke(level, player);
            player.displayClientMessage(Component.translatable("item.contraband.flintlock_rifle.choked"), true);
            player.getCooldowns().addCooldown(this, CHOKE_COOLDOWN);
            return;
        }
        RifleAmmo.Stats ammo = RifleAmmo.statsFor(id);
        clearLoad(stack);
        // powder is spent by chance when a shot goes off; a click-era rifle at 0 charges still fires
        if (!creative && powder(stack) > 0 && level.random.nextFloat() < ContrabandConfig.PlundererRifle.POWDER_USE_CHANCE.get()) {
            setPowder(stack, powder(stack) - 1);
        }
        Vec3 look = player.getLookAngle();
        RifleBallistics.firePlayerShot(level, player, player.getEyePosition(), look, ammo, RANGE);
        player.getCooldowns().addCooldown(this, FIRE_COOLDOWN);
        player.push(-look.x * 0.15, 0.05, -look.z * 0.15);
        player.hurtMarked = true;
        player.connection.send(new ClientboundSetEntityMotionPacket(player));
        stack.hurtAndBreak(1, player, p -> p.broadcastBreakEvent(hand));
    }

    /** A choked ball is thrown out like a dropped item (Player.drop(stack, true) is the Q-key path; fires ItemTossEvent). */
    private static void throwBall(ServerPlayer player, String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        Item item = rl == null ? null : ForgeRegistries.ITEMS.getValue(rl);
        if (item == null || item == Items.AIR) return;   // the nugget's mod was removed: nothing to throw
        player.drop(new ItemStack(item), true);
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        // aiming also ticks; only a load plays the half-way ramrod sound
        if (!level.isClientSide && !isLoaded(stack) && remaining == getUseDuration(stack) - LOAD_TICKS / 2) {
            RifleBallistics.cue(level, user, RifleBallistics.Cue.LOAD_MIDDLE);
        }
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int timeLeft) {
        if (level.isClientSide || !(user instanceof Player player)) return;
        if (!ContrabandConfig.Plunderer.WEAPONS_ENABLED.get()) return;
        if (isLoaded(stack)) {   // aim: release to fire
            if (player instanceof ServerPlayer sp) fire(sp, stack, user.getUsedItemHand());
            return;
        }
        // load: crossbow parity, it completes on release once held long enough (CrossbowItem.releaseUsing)
        if (getUseDuration(stack) - timeLeft < LOAD_TICKS) return;
        boolean creative = player.getAbilities().instabuild;
        if (!creative && powder(stack) <= 0) return;
        ItemStack ball = findBall(player);   // re-scan: the inventory may have changed during the hold
        String id;
        if (ball != null) {
            ResourceLocation key = ForgeRegistries.ITEMS.getKey(ball.getItem());   // read before shrink may empty the stack
            id = key == null ? DEFAULT_BALL : key.toString();
        } else if (creative) {
            id = DEFAULT_BALL;
        } else {
            return;
        }
        if (!creative && ball != null) ball.shrink(1);   // the nugget only; powder is spent when the rifle fires
        stack.getOrCreateTag().putBoolean(LOADED, true);
        stack.getTag().putString(BALL, id);
        RifleBallistics.cue(level, player, RifleBallistics.Cue.LOAD_END);
    }

    // CROSSBOW while loading (vanilla third-person charge pose), CUSTOM while aiming (RifleClientExtensions)
    @Override public UseAnim getUseAnimation(ItemStack stack) { return isLoaded(stack) ? UseAnim.CUSTOM : UseAnim.CROSSBOW; }
    @Override public int getUseDuration(ItemStack stack) { return 72000; }   // load completes on release after LOAD_TICKS; aim ends on release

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
        tooltip.add(Component.translatable("item.contraband.flintlock_rifle.tooltip.powder", powder(stack), MAX_POWDER)
                .withStyle(ChatFormatting.DARK_GRAY));
        if (isLoaded(stack)) {
            ResourceLocation id = ResourceLocation.tryParse(ballOrDefault(stack));
            Item nugget = id == null ? null : ForgeRegistries.ITEMS.getValue(id);
            Component name = nugget == null || nugget == Items.AIR ? Component.literal("?") : nugget.getDescription();
            tooltip.add(Component.translatable("item.contraband.flintlock_rifle.tooltip.loaded", name).withStyle(ChatFormatting.GOLD));
        }
    }
}
