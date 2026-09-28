package com.temog.contraband.content.confetti;

import com.mojang.serialization.Codec;
import net.minecraft.core.particles.ParticleType;

/**
 * E3, T2. HEAD-created shared type. Bonus: {@code /particle contraband:confetti_dyed 16711680 ~ ~1 ~} works through
 * {@link DyedParticleOptions#DESERIALIZER}.
 */
public final class DyedParticleType extends ParticleType<DyedParticleOptions> {
    private final Codec<DyedParticleOptions> codec = Codec.INT.xmap(c -> new DyedParticleOptions(this, c), DyedParticleOptions::rgb);

    public DyedParticleType(boolean overrideLimiter) {
        super(overrideLimiter, DyedParticleOptions.DESERIALIZER);
    }

    @Override
    public Codec<DyedParticleOptions> codec() {
        return codec;
    }
}
