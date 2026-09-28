package com.temog.contraband.content.bubbleblower;

import com.temog.contraband.registry.ContrabandRegistries;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.registries.RegistryObject;

/** F1.5 registry entries (CONVENTIONS s4). Registered unconditionally; the config gates behaviour only. */
public final class BubbleBlowerRegistry {
    private BubbleBlowerRegistry() {}

    /** Client-side meta particle that puffs Supplementaries' suds for a few ticks (client/bubbleblower/SudsEmitterParticle). */
    public static final RegistryObject<SimpleParticleType> SUDS_EMITTER =
            ContrabandRegistries.PARTICLE_TYPES.register("suds_emitter", () -> new SimpleParticleType(true));

    /** Called first from BubbleBlowerFeature.init: loads this class, so SUDS_EMITTER is queued before RegisterEvent. */
    static void bootstrap() {}
}
