package com.temog.contraband.content.plunderer;

import com.temog.contraband.Contraband;
import com.temog.contraband.registry.ContrabandRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.registries.RegistryObject;

/**
 * Frozen registration API for A1 (spec {@code docs/translation/A1.md} s3 item 4). L1/L2 lanes compile against these
 * fields; do not change signatures without re-checking both lanes.
 */
public final class PlundererRegistry {
    private PlundererRegistry() {}

    public static final RegistryObject<EntityType<PlundererEntity>> PLUNDERER = ContrabandRegistries.ENTITY_TYPES.register("plunderer",
            () -> EntityType.Builder.<PlundererEntity>of(PlundererEntity::new, MobCategory.MONSTER)
                    .canSpawnFarFromPlayer()
                    .sized(0.6F, 1.95F)
                    .clientTrackingRange(8)
                    .build(Contraband.id("plunderer").toString()));

    public static final RegistryObject<ForgeSpawnEggItem> PLUNDERER_SPAWN_EGG = ContrabandRegistries.ITEMS.register("plunderer_spawn_egg",
            () -> new ForgeSpawnEggItem(PLUNDERER, 0x6b5745, 0xe89e64, new Item.Properties()));

    public static final RegistryObject<SoundEvent> PLUNDERER_AMBIENT = sound("entity.plunderer.ambient");
    public static final RegistryObject<SoundEvent> PLUNDERER_HURT = sound("entity.plunderer.hurt");
    public static final RegistryObject<SoundEvent> PLUNDERER_DEATH = sound("entity.plunderer.death");
    public static final RegistryObject<SoundEvent> PLUNDERER_CELEBRATE = sound("entity.plunderer.celebrate");

    private static RegistryObject<SoundEvent> sound(String path) {
        return ContrabandRegistries.SOUND_EVENTS.register(path, () -> SoundEvent.createVariableRangeEvent(Contraband.id(path)));
    }

    /** Forces class-loading from PlundererFeature.init, before RegisterEvent. */
    static void init() {}
}
