package com.temog.contraband.registry;

import com.temog.contraband.Contraband;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

/** Tag keys used by more than one feature, plus the {@code contraband:<path>} tag factories. */
public final class ContrabandTags {
    private ContrabandTags() {}

    // cross-feature tag constants go here, grouped by the feature that introduced them (HEAD integration only)

    // A1
    public static final TagKey<EntityType<?>> ILLAGERS = entity("illagers");

    // A2ab (A3a reads both through AbandonShipGoal)
    public static final TagKey<EntityType<?>> CAN_STEER_BOATS = entity("can_steer_boats");
    public static final TagKey<EntityType<?>> CAN_ENTITY_DISMOUNT_FROM = entity("can_entity_dismount_from");

    public static TagKey<Block> block(String path) {
        return TagKey.create(Registries.BLOCK, Contraband.id(path));
    }

    public static TagKey<Item> item(String path) {
        return TagKey.create(Registries.ITEM, Contraband.id(path));
    }

    public static TagKey<EntityType<?>> entity(String path) {
        return TagKey.create(Registries.ENTITY_TYPE, Contraband.id(path));
    }
}
