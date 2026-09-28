// New (Contraband), adapted from Supplementaries 3.9.9 reg/ModCreativeTabs.java (creative-tab placement) and vanilla
// DispenseItemBehavior.java:459-464 (per-vanilla-head dispenser equip behaviour; gap fix, not present in the upstream
// Supplementaries spider source, spec correction 7) (Supplementaries Team License 1.5; redistribution permitted by
// the owner, see README credits).
package com.temog.contraband.content.spiderhead;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.registry.ContrabandCreativeTabs;
import net.mehvahdjukaar.moonlight.api.platform.RegHelper;
import net.minecraft.core.BlockSource;
import net.minecraft.core.dispenser.DispenseItemBehavior;
import net.minecraft.core.dispenser.OptionalDispenseItemBehavior;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;

public final class SpiderHeadFeature {
    private SpiderHeadFeature() {}

    private static final DispenseItemBehavior EQUIP_HEAD = new OptionalDispenseItemBehavior() {
        @Override
        protected ItemStack execute(BlockSource source, ItemStack stack) {
            this.setSuccess(ArmorItem.dispenseArmor(source, stack));          // vanilla head behaviour, DispenseItemBehavior.java:459-464
            return stack;
        }
    };

    public static void init(IEventBus modBus) {
        SpiderHeadRegistry.init();
        MinecraftForge.EVENT_BUS.addListener(SpiderHeadEvents::onLivingDrops);
        ContrabandCreativeTabs.addAfter(CreativeModeTabs.FUNCTIONAL_BLOCKS, () -> Items.CREEPER_HEAD,
                SpiderHeadRegistry.SPIDER_HEAD_ITEM, ContrabandConfig.SpiderHead.ENABLED);
        RegHelper.addDynamicDispenserBehaviorRegistration(e -> {               // Moonlight re-runs this on every reload
            if (ContrabandConfig.SpiderHead.ENABLED.get()) e.register(SpiderHeadRegistry.SPIDER_HEAD_ITEM.get(), EQUIP_HEAD);
        });
    }
}
