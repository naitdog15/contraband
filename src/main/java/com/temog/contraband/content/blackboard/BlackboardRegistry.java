package com.temog.contraband.content.blackboard;

import com.temog.contraband.Contraband;
import com.temog.contraband.registry.ContrabandRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.RegistryObject;

/**
 * F2.4 registry entries (CONVENTIONS s4): Supplementaries 3.9.9's two blackboard sound events under our namespace
 * (sounds.json holds their ogg lists). Registered unconditionally; the config gates behaviour only.
 */
public final class BlackboardRegistry {
    private BlackboardRegistry() {}

    /** Chalk scratch when a pixel is drawn directly on a blackboard (BlackboardBlockMixin). */
    public static final RegistryObject<SoundEvent> DRAW = sound("block.blackboard.draw");
    /** A changed drawing saved from the blackboard screen (BlackboardBlockTileMixin). */
    public static final RegistryObject<SoundEvent> DRAW_COMPLETE = sound("block.blackboard.draw_complete");

    private static RegistryObject<SoundEvent> sound(String path) {
        return ContrabandRegistries.SOUND_EVENTS.register(path, () -> SoundEvent.createVariableRangeEvent(Contraband.id(path)));
    }

    /** Called first from BlackboardFeature.init: loads this class, so both events are queued before RegisterEvent. */
    static void bootstrap() {}
}
