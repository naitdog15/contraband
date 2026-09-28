package com.temog.contraband.content.confetti;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;

/**
 * E3, T2: a colour-carrying {@link ParticleOptions} so dyed confetti/streamer particles still go through
 * {@code Level.addParticle} (honours the player's particle setting and the 32-block cull; see E3.md s0 item 5),
 * unlike creating a particle directly through {@code ParticleEngine}. HEAD-created shared type.
 */
public record DyedParticleOptions(ParticleType<DyedParticleOptions> type, int rgb) implements ParticleOptions {

    @SuppressWarnings("deprecation")
    public static final ParticleOptions.Deserializer<DyedParticleOptions> DESERIALIZER = new ParticleOptions.Deserializer<>() {
        @Override
        public DyedParticleOptions fromCommand(ParticleType<DyedParticleOptions> type, StringReader reader) throws CommandSyntaxException {
            reader.expect(' ');
            return new DyedParticleOptions(type, reader.readInt());
        }

        @Override
        public DyedParticleOptions fromNetwork(ParticleType<DyedParticleOptions> type, FriendlyByteBuf buf) {
            return new DyedParticleOptions(type, buf.readInt());
        }
    };

    @Override
    public ParticleType<DyedParticleOptions> getType() {
        return type;
    }

    @Override
    public void writeToNetwork(FriendlyByteBuf buf) {
        buf.writeInt(rgb);
    }

    @Override
    public String writeToString() {
        return BuiltInRegistries.PARTICLE_TYPE.getKey(type) + " " + rgb;
    }

    // ColorParticleOption reads ARGB the same way (rgb is masked to 24 bits at the source, ConfettiColors).
    public float red() {
        return ((rgb >> 16) & 0xFF) / 255f;
    }

    public float green() {
        return ((rgb >> 8) & 0xFF) / 255f;
    }

    public float blue() {
        return (rgb & 0xFF) / 255f;
    }
}
