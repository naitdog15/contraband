// B2s: mirrors Supplementaries 3.9.9 client/cannon/CannonChargeHud.java:107-125 (depth test restored after the HUD).
package com.temog.contraband.client.blockcannon;

import com.mojang.blaze3d.systems.RenderSystem;
import com.temog.contraband.content.blockcannon.BlockCannonFeature;
import net.mehvahdjukaar.supplementaries.client.cannon.CannonController;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;

public final class BlockCannonClient {
    private BlockCannonClient() {}

    /** Registered by Supplementaries as registerAbove(EXPERIENCE_BAR, "cannon_charge_overlay", ...). */
    private static final ResourceLocation CANNON_CHARGE_OVERLAY =
            new ResourceLocation("supplementaries", "cannon_charge_overlay");

    public static void init(IEventBus modBus) {
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, BlockCannonClient::onOverlayPost);
    }

    private static void onOverlayPost(RenderGuiOverlayEvent.Post event) {
        if (!CANNON_CHARGE_OVERLAY.equals(event.getOverlay().id())) return;
        // Same condition under which CannonChargeHud.render disabled the depth test (A CannonChargeHud.java:23,141).
        if (Minecraft.getInstance().options.hideGui || !CannonController.isActive()) return;
        if (!BlockCannonFeature.fixesActive()) return;
        RenderSystem.enableDepthTest();
    }
}
