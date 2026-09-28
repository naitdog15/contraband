// B1 translation spec s3.9.
package com.temog.contraband.client.cannonboat;

import com.temog.contraband.content.cannonboat.CannonBoatRegistry;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

public final class CannonBoatClient {
    private CannonBoatClient() {}

    public static void init(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions e) ->
                e.registerLayerDefinition(CannonBoatRenderer.CANNON_MODEL, CannonBoatRenderer::createMesh));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) ->
                e.registerEntityRenderer(CannonBoatRegistry.CANNON_BOAT.get(), CannonBoatRenderer::new));
        modBus.addListener((FMLClientSetupEvent e) ->
                e.enqueueWork(() -> MenuScreens.register(CannonBoatRegistry.MENU.get(), CannonBoatScreen::new)));
        modBus.addListener((RegisterGuiOverlaysEvent e) ->
                e.registerAbove(VanillaGuiOverlay.HOTBAR.id(), "cannon_boat", CannonBoatHud::render));
        MinecraftForge.EVENT_BUS.addListener(CannonBoatClientControl::onClientTick);
        MinecraftForge.EVENT_BUS.addListener(CannonBoatHud::onRenderOverlayPre);
    }
}
