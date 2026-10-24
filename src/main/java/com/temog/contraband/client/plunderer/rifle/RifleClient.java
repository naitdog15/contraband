package com.temog.contraband.client.plunderer.rifle;

import com.temog.contraband.content.plunderer.weapon.FlintlockRifleItem;
import com.temog.contraband.content.plunderer.weapon.RifleRegistry;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** Client wiring for the Flintlock Rifle: hand poses, scope, particles. Called from PlundererClient.init. */
public final class RifleClient {
    private RifleClient() {}

    public static void init(IEventBus modBus) {
        FlintlockRifleItem.clientExtensions = () -> RifleClientExtensions.INSTANCE;   // before items are constructed (Item.java:103,400-408)
        modBus.addListener((RegisterParticleProvidersEvent e) -> {
            e.registerSpriteSet(RifleRegistry.FLASH.get(), RifleFlashParticle.Provider::new);
            e.registerSpriteSet(RifleRegistry.SMOKE.get(), RifleSmokeParticle.Provider::new);
        });
        modBus.addListener((RegisterGuiOverlaysEvent e) ->
                e.registerAbove(VanillaGuiOverlay.SPYGLASS.id(), "rifle_scope", RifleScopeOverlay::render));
        modBus.addListener((FMLClientSetupEvent e) -> e.enqueueWork(RifleScope::registerItemProperties));
        MinecraftForge.EVENT_BUS.addListener(RifleScope::onComputeFov);
        MinecraftForge.EVENT_BUS.addListener(RifleScope::onRenderHand);
    }
}
