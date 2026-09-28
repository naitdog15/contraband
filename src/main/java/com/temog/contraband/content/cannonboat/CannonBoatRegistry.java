// B1 translation spec s3.7. Registered unconditionally (CONVENTIONS s4); disabled only via config at use time.
package com.temog.contraband.content.cannonboat;

import com.temog.contraband.Contraband;
import com.temog.contraband.registry.ContrabandRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.registries.RegistryObject;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Entity, item and menu registrations for the cannon boat/raft. {@link #TYPES} is an explicit list, never
 * {@code Boat.Type.values()} (another mod could inject values; B1 translation spec s3.7).
 */
public final class CannonBoatRegistry {
    private CannonBoatRegistry() {}

    public static final List<Boat.Type> TYPES = List.of(Boat.Type.OAK, Boat.Type.SPRUCE, Boat.Type.BIRCH,
            Boat.Type.JUNGLE, Boat.Type.ACACIA, Boat.Type.CHERRY, Boat.Type.DARK_OAK, Boat.Type.MANGROVE,
            Boat.Type.BAMBOO);   // vanilla tab order

    public static final RegistryObject<EntityType<CannonBoatEntity>> CANNON_BOAT = ContrabandRegistries.ENTITY_TYPES
            .register("cannon_boat", () -> EntityType.Builder.<CannonBoatEntity>of(CannonBoatEntity::new, MobCategory.MISC)
                    .sized(1.375F, 0.5625F).clientTrackingRange(10).build(Contraband.id("cannon_boat").toString()));

    private static final Map<Boat.Type, RegistryObject<CannonBoatItem>> ITEMS = new EnumMap<>(Boat.Type.class);

    static {
        for (Boat.Type t : TYPES) {
            String name = t == Boat.Type.BAMBOO ? "cannon_raft_bamboo" : "cannon_boat_" + t.getSerializedName();
            ITEMS.put(t, ContrabandRegistries.ITEMS.register(name, () -> new CannonBoatItem(t, new Item.Properties().stacksTo(1))));
        }
    }

    public static final RegistryObject<MenuType<CannonBoatMenu>> MENU = ContrabandRegistries.MENU_TYPES
            .register("cannon_boat", () -> IForgeMenuType.create(CannonBoatMenu::new));

    /** Falls back to the oak entry so a caller never has to null-check a type outside {@link #TYPES}. */
    public static RegistryObject<CannonBoatItem> itemObject(Boat.Type t) {
        return ITEMS.getOrDefault(t, ITEMS.get(Boat.Type.OAK));
    }

    public static Item item(Boat.Type t) {
        return itemObject(t).get();
    }

    /** Forces this class to load before RegisterEvent fires. Called from CannonBoatFeature.init. */
    static void init() {}
}
