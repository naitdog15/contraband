package com.temog.contraband.content.plunderer.weapon;

import com.temog.contraband.Contraband;
import com.temog.contraband.registry.ContrabandRegistries;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.RegistryObject;

/** Flintlock rifle sounds and particle types (plunderer v2). bootstrap() is called from PlundererWeaponFeature.init so the fields exist before RegisterEvent. */
public final class RifleRegistry {
    private RifleRegistry() {}

    public static final RegistryObject<SoundEvent> FIRE = sound("item.flintlock_rifle.fire");
    public static final RegistryObject<SoundEvent> COCK = sound("item.flintlock_rifle.cock");
    public static final RegistryObject<SoundEvent> LOCK = sound("item.flintlock_rifle.lock");
    public static final RegistryObject<SoundEvent> LOAD_START = sound("item.flintlock_rifle.load_start");
    public static final RegistryObject<SoundEvent> LOAD_MIDDLE = sound("item.flintlock_rifle.load_middle");
    public static final RegistryObject<SoundEvent> LOAD_END = sound("item.flintlock_rifle.load_end");
    public static final RegistryObject<SoundEvent> DRY_FIRE = sound("item.flintlock_rifle.dry_fire");
    public static final RegistryObject<SoundEvent> IMPACT = sound("item.flintlock_rifle.impact");

    public static final RegistryObject<SimpleParticleType> FLASH =
            ContrabandRegistries.PARTICLE_TYPES.register("rifle_flash", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> SMOKE =
            ContrabandRegistries.PARTICLE_TYPES.register("rifle_smoke", () -> new SimpleParticleType(false));

    private static RegistryObject<SoundEvent> sound(String path) {
        return ContrabandRegistries.SOUND_EVENTS.register(path, () -> SoundEvent.createVariableRangeEvent(Contraband.id(path)));
    }

    static void bootstrap() {}
}
