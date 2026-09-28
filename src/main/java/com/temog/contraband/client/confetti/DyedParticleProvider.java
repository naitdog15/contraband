// E3, s3.12. Wraps a Supplementaries ParticleProvider<SimpleParticleType> factory (mirrors
// H/client/particles/ConfettiParticle.java:163-176, StreamerParticle.java:77-91) and colours the produced
// particle from our DyedParticleOptions.
package com.temog.contraband.client.confetti;

import com.temog.contraband.content.confetti.DyedParticleOptions;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.core.particles.SimpleParticleType;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

public final class DyedParticleProvider implements ParticleProvider<DyedParticleOptions> {
    private final ParticleProvider<SimpleParticleType> inner;
    private final Supplier<SimpleParticleType> innerType;

    public DyedParticleProvider(ParticleProvider<SimpleParticleType> inner, Supplier<SimpleParticleType> innerType) {
        this.inner = inner;
        this.innerType = innerType;
    }

    @Nullable
    @Override
    public Particle createParticle(DyedParticleOptions o, ClientLevel level, double x, double y, double z,
                                    double xs, double ys, double zs) {
        // Supp factories ignore the type arg they receive, so passing our own innerType is safe.
        Particle p = inner.createParticle(innerType.get(), level, x, y, z, xs, ys, zs);
        if (p != null) {
            p.setColor(o.red(), o.green(), o.blue());
        }
        return p;
    }
}
