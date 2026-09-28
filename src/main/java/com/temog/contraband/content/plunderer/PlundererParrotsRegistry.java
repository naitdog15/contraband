// A5 translation spec (docs/translation/A5.md) s3.5. Separate holder from A1's PlundererRegistry so A5 owns its
// own registration file (CONVENTIONS s4 point 2).
package com.temog.contraband.content.plunderer;

import com.temog.contraband.Contraband;
import com.temog.contraband.registry.ContrabandRegistries;

import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.RegistryObject;

public final class PlundererParrotsRegistry {
    private PlundererParrotsRegistry() {}

    public static final RegistryObject<SoundEvent> PARROT_IMITATE_PLUNDERER =
            ContrabandRegistries.SOUND_EVENTS.register("entity.parrot.imitate.plunderer",
                    () -> SoundEvent.createVariableRangeEvent(Contraband.id("entity.parrot.imitate.plunderer")));

    /** Forces class-loading from PlundererParrotsFeature.init, before RegisterEvent. */
    static void init() {}
}
