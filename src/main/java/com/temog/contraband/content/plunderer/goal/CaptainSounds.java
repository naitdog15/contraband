// New (plunderer v2, lord lane). Sound registry holder for the Plunderlord and the shadow step.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.Contraband;
import com.temog.contraband.registry.ContrabandRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.registries.RegistryObject;

public final class CaptainSounds {
    private CaptainSounds() {}

    public static final RegistryObject<SoundEvent> CLOAK = sound("entity.plunderlord.cloak");
    public static final RegistryObject<SoundEvent> MATERIALIZE = sound("entity.plunderlord.materialize");
    public static final RegistryObject<SoundEvent> DECOY_POP = sound("entity.plunderlord.decoy_pop");
    public static final RegistryObject<SoundEvent> DECLOAK = sound("entity.plunderlord.decloak");
    public static final RegistryObject<SoundEvent> SHADOW_STEP = sound("entity.plunderer.shadow_step");

    private static RegistryObject<SoundEvent> sound(String path) {
        return ContrabandRegistries.SOUND_EVENTS.register(path, () -> SoundEvent.createVariableRangeEvent(Contraband.id(path)));
    }

    /**
     * Forces class-loading from PlundererFeature.init, before RegisterEvent. Touching this class after RegisterEvent
     * crashes (DeferredRegister refuses late registration), so nothing may reference it until that hook exists
     * (lord INTEGRATION.md section 1).
     */
    public static void init() {}

    public static void play(ServerLevel level, double x, double y, double z, RegistryObject<SoundEvent> sound,
                            SoundEvent fallback, SoundSource source, float volume, float pitch) {
        // The fallback is defence in depth only; the registry object is always present once registration has run.
        level.playSound(null, x, y, z, sound.isPresent() ? sound.get() : fallback, source, volume, pitch);
    }
}
