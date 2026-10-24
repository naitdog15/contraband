package com.temog.contraband.client.plunderer.rifle;

import javax.annotation.Nullable;

import com.temog.contraband.Contraband;
import com.temog.contraband.content.plunderer.weapon.FlintlockRifleItem;
import com.temog.contraband.content.plunderer.weapon.PlundererWeaponRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraftforge.client.event.ComputeFovModifierEvent;
import net.minecraftforge.client.event.RenderHandEvent;

/** First-person scope state for the loaded rifle: slight zoom, hands hidden, and the "aiming" model property. */
public final class RifleScope {
    // Astra scope brief: slight zoom; like the spyglass it ignores the FOV-effects slider (an aiming aid)
    public static final float ZOOM = 0.82F;

    private RifleScope() {}

    public static boolean isScoped(@Nullable Player p) {
        Minecraft mc = Minecraft.getInstance();
        return p != null && p == mc.player
                && mc.options.getCameraType().isFirstPerson()
                && p.isUsingItem()
                && p.getUseItem().is(PlundererWeaponRegistry.FLINTLOCK_RIFLE.get())
                && FlintlockRifleItem.isLoaded(p.getUseItem());
    }

    public static void onComputeFov(ComputeFovModifierEvent e) {
        if (isScoped(e.getPlayer())) e.setNewFovModifier(e.getNewFovModifier() * ZOOM);
    }

    public static void onRenderHand(RenderHandEvent e) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        Item rifle = PlundererWeaponRegistry.FLINTLOCK_RIFLE.get();
        if (isScoped(p)) {
            e.setCanceled(true);   // both hands hidden, like the spyglass (ItemInHandRenderer.java:360)
        } else if (p.isUsingItem() && p.getUseItem().is(rifle) && e.getHand() != p.getUsedItemHand()) {
            e.setCanceled(true);   // other hand hidden while loading; crossbow parity (ItemInHandRenderer.java:335-353)
        } else if (!p.isUsingItem() && e.getHand() == InteractionHand.OFF_HAND && p.getMainHandItem().is(rifle)
                && FlintlockRifleItem.isLoaded(p.getMainHandItem())) {
            e.setCanceled(true);   // charged-crossbow parity (ItemInHandRenderer.java:340-341)
        }
    }

    public static void registerItemProperties() {
        ItemProperties.register(PlundererWeaponRegistry.FLINTLOCK_RIFLE.get(), Contraband.id("aiming"),
                (stack, level, entity, seed) -> entity != null && entity.isUsingItem() && entity.getUseItem() == stack
                        && FlintlockRifleItem.isLoaded(stack) ? 1.0F : 0.0F);
    }
}
