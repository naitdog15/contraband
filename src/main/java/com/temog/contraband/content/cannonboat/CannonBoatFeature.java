// B1 translation spec s3.8. The neighbour and the enabled gate are suppliers, evaluated only when the tab event
// fires. S1-3 adds a TagReloadHooks registration to invalidate the per-boat cached ballistic data on tag reload
// (the recompute itself happens lazily in CannonBoatEntity.serverSync, not in this hook).
package com.temog.contraband.content.cannonboat;

import com.temog.contraband.hooks.TagReloadHooks;
import com.temog.contraband.registry.ContrabandCreativeTabs;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraftforge.eventbus.api.IEventBus;

public final class CannonBoatFeature {
    private CannonBoatFeature() {}

    public static void init(IEventBus modBus) {
        CannonBoatRegistry.init();
        for (Boat.Type t : CannonBoatRegistry.TYPES) {
            ContrabandCreativeTabs.addAfter(CreativeModeTabs.TOOLS_AND_UTILITIES, () -> chestBoatOf(t),
                    CannonBoatRegistry.itemObject(t), CannonBoatEntity::isFeatureEnabled);
        }
        TagReloadHooks.register("B1", access -> CannonBoatEntity.invalidateBallistics());
    }

    /** H reg/ModCreativeTabs.java:188-199 anchors; MC/.../vehicle/ChestBoat.java:99-131 vanilla ids. */
    private static Item chestBoatOf(Boat.Type t) {
        return switch (t) {
            case OAK -> Items.OAK_CHEST_BOAT;
            case SPRUCE -> Items.SPRUCE_CHEST_BOAT;
            case BIRCH -> Items.BIRCH_CHEST_BOAT;
            case JUNGLE -> Items.JUNGLE_CHEST_BOAT;
            case ACACIA -> Items.ACACIA_CHEST_BOAT;
            case CHERRY -> Items.CHERRY_CHEST_BOAT;
            case DARK_OAK -> Items.DARK_OAK_CHEST_BOAT;
            case MANGROVE -> Items.MANGROVE_CHEST_BOAT;
            case BAMBOO -> Items.BAMBOO_CHEST_RAFT;
        };
    }
}
