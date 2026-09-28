package com.temog.contraband.content.smallfixes;

import com.temog.contraband.config.ContrabandConfig;
import net.mehvahdjukaar.moonlight.api.item.additional_placements.AdditionalItemPlacementsAPI;
import net.mehvahdjukaar.moonlight.api.platform.RegHelper;
import net.mehvahdjukaar.moonlight.api.util.DispenserHelper;
import net.mehvahdjukaar.supplementaries.configs.CommonConfigs;
import net.mehvahdjukaar.supplementaries.reg.ModRegistry;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.Tags;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

/**
 * F1.6 small 1.20.1 fixes: bellows entity push (mixin/supplementaries/BellowsBlockTileMixin, gated by
 * {@link #enabled()}), a lunch basket in a dispenser (empties, then places when empty, Q2 default (iii)), and the
 * slimeball dispenser gate (moved out of the axe||jar||key loop, matching the player-side rule). No block, item,
 * sound or particle is registered, so there is no separate registry holder for this feature.
 */
public final class SmallFixesFeature {
    private SmallFixesFeature() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(SmallFixesFeature::onCommonSetup);
    }

    /** Read at use time (inside mixins and Moonlight listeners), never in a static initialiser (CONVENTIONS s6). */
    public static boolean enabled() {
        return ContrabandConfig.SmallFixes.ENABLED.get();
    }

    private static void onCommonSetup(FMLCommonSetupEvent event) {
        // main thread: Moonlight keeps listeners in plain ArrayLists (ML/api/util/DispenserHelper.java:38-46);
        // same pattern as F1.5's BubbleBlowerFeature
        event.enqueueWork(() -> {
            // LOW runs before Supplementaries' NORMAL listener, so Supplementaries' EmptyContainerItemBehavior
            // (created later) captures our place behaviour as its fallback: empty first, else place = Q2 (iii)
            RegHelper.addDynamicDispenserBehaviorRegistration(SmallFixesFeature::registerBasket, DispenserHelper.Priority.LOW);
            // NORMAL, added after Supplementaries' own NORMAL listener (Supplementaries.java, mod constructor),
            // so our slimeball behaviour sits where Supplementaries' in-loop one used to
            RegHelper.addDynamicDispenserBehaviorRegistration(SmallFixesFeature::registerSlimeballs, DispenserHelper.Priority.NORMAL);
        });
    }

    private static void registerBasket(DispenserHelper.Event event) {
        if (!enabled() || !CommonConfigs.General.DISPENSERS.get()) return;
        if (!CommonConfigs.Tools.LUNCH_BOX_ENABLED.get() || !CommonConfigs.Tools.LUNCH_BOX_PLACEABLE.get()) return;
        Item basket = ModRegistry.LUNCH_BASKET_ITEM.get();
        if (!AdditionalItemPlacementsAPI.hasBehavior(basket)) return;   // placeable was off at startup
        event.register(new LunchBasketPlaceBehavior(basket));
    }

    private static void registerSlimeballs(DispenserHelper.Event event) {
        if (!enabled() || !CommonConfigs.General.DISPENSERS.get()) return;
        if (!CommonConfigs.Tweaks.SLIMED_EFFECT.get() || !CommonConfigs.Tweaks.THROWABLE_SLIMEBALLS.get()) return;
        for (Holder<Item> h : BuiltInRegistries.ITEM.getTagOrEmpty(Tags.Items.SLIMEBALLS)) {
            event.register(new SlimeballDispenseBehavior(h.value()));
        }
    }
}
