package com.temog.contraband.content.plunderer.weapon;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.registry.ContrabandCreativeTabs;

import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;

/** Registers the plunderer weapons, the cutlass backstab listener and the creative tab entries. */
public final class PlundererWeaponFeature {
    private PlundererWeaponFeature() {}

    public static void init(IEventBus modBus) {
        PlundererWeaponRegistry.init();
        RifleRegistry.bootstrap();   // rifle sounds + particle types, before RegisterEvent
        MinecraftForge.EVENT_BUS.addListener(CutlassEvents::onLivingHurt);
        MinecraftForge.EVENT_BUS.addListener(RifleDelayedShots::onLevelTick);
        MinecraftForge.EVENT_BUS.addListener(RifleDelayedShots::onLevelUnload);
        ContrabandCreativeTabs.addAfter(CreativeModeTabs.COMBAT, () -> Items.DIAMOND_SWORD,
                PlundererWeaponRegistry.CUTLASS, PlundererWeaponFeature::enabled);
        ContrabandCreativeTabs.addAfter(CreativeModeTabs.COMBAT, () -> Items.CROSSBOW,
                PlundererWeaponRegistry.FLINTLOCK_RIFLE, PlundererWeaponFeature::enabled);
    }

    public static boolean enabled() {
        return ContrabandConfig.Plunderer.ENABLED.get() && ContrabandConfig.Plunderer.WEAPONS_ENABLED.get();
    }
}
