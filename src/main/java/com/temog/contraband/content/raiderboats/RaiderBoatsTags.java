package com.temog.contraband.content.raiderboats;

import com.temog.contraband.registry.ContrabandTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;

public final class RaiderBoatsTags {
    /** Mobs that get the smart boat dismount goal. Mirrors supplementaries:can_dismount_boats (H/.../ModTags.java:114). */
    public static final TagKey<EntityType<?>> CAN_DISMOUNT_BOATS = ContrabandTags.entity("can_dismount_boats");
    /** Mobs whose goal aims and fires their cannon boat. D1 fixed: one name in code and data (upstream code said
     *  {@code can_use_cannon_boat}, data said {@code can_use_cannon_boats.json}; H/reg/ModTags.java:115). */
    public static final TagKey<EntityType<?>> CAN_USE_CANNON_BOATS = ContrabandTags.entity("can_use_cannon_boats");

    private RaiderBoatsTags() {}
}
